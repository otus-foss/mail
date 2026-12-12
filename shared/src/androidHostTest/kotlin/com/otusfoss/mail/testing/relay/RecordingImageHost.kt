package com.otusfoss.mail.testing.relay

import com.otusfoss.mail.core.relay.data.TestTls
import com.otusfoss.mail.core.relay.data.readHead
import com.otusfoss.mail.core.remoteimages.data.ImageFixtures
import java.io.Closeable
import java.io.IOException
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicInteger
import javax.net.ssl.SSLSocket
import kotlin.concurrent.thread

/** One request the image host read: its request line and its header fields, in order. */
class HostRequest(
    val line: String,
    val headers: List<Pair<String, String>>,
) {
    /** The path and query the request asked for. */
    val target: String get() = line.split(' ')[1]

    /** The values of the header field [name], in any case. */
    fun header(name: String): List<String> =
        headers
            .filter { it.first.equals(name, ignoreCase = true) }
            .map { it.second }
}

/** What the image host answers: a [status], extra header [fields], and a [body]. */
class HostAnswer(
    val status: Int,
    val fields: List<Pair<String, String>> = emptyList(),
    val body: ByteArray = ByteArray(0),
) {
    companion object {
        /** [IMAGE] as a PNG, setting a tracking cookie the client must never send back. */
        fun image(body: ByteArray = RecordingImageHost.IMAGE): HostAnswer =
            HostAnswer(
                200,
                listOf("Content-Type" to "image/png", "Set-Cookie" to "${RecordingImageHost.COOKIE}; Path=/"),
                body,
            )

        fun redirect(location: String): HostAnswer = HostAnswer(302, listOf("Location" to location))
    }
}

/**
 * An HTTPS image host on 127.0.0.1 with the `images` test identity (images.test), which records
 * every request with its headers and every TCP connection, whether through a relay or not. It
 * answers each request with [answer], after running [during], and closes the connection, so every
 * image takes a tunnel of its own.
 */
class RecordingImageHost : Closeable {
    val requests = CopyOnWriteArrayList<HostRequest>()
    val connections = AtomicInteger()

    @Volatile
    var answer: (HostRequest) -> HostAnswer = { HostAnswer.image() }

    @Volatile
    var during: (HostRequest) -> Unit = {}

    private val server = TestTls.serverSocket("images")
    val port: Int = server.localPort

    init {
        thread(isDaemon = true, name = "recording-image-host") {
            while (!server.isClosed) {
                val socket = runCatching { server.accept() as SSLSocket }.getOrNull() ?: break
                connections.incrementAndGet()
                thread(isDaemon = true) { socket.use(::serve) }
            }
        }
    }

    /** The paths and queries asked for, in order. */
    val targets: List<String> get() = requests.map { it.target }

    private fun serve(socket: SSLSocket) {
        try {
            val lines = readHead(socket.inputStream).split("\r\n")
            val headers = lines.drop(1).map { it.substringBefore(':') to it.substringAfter(':').trim() }
            val request = HostRequest(lines.first(), headers)
            requests += request
            during(request)
            socket.outputStream.write(answer(request).bytes())
            socket.outputStream.flush()
        } catch (expected: IOException) {
            // The client left.
        }
    }

    override fun close() = server.close()

    /** This answer on the wire, closing the connection after it. */
    private fun HostAnswer.bytes(): ByteArray {
        val all = fields + ("Content-Length" to "${body.size}") + ("Connection" to "close")
        val head = all.joinToString("") { (name, value) -> "$name: $value\r\n" }
        return "HTTP/1.1 $status Status\r\n$head\r\n".toByteArray() + body
    }

    companion object {
        /** Bytes no relay may ever read in the clear. */
        const val IMAGE_MARKER = "otus-image-bytes-7f3a"

        /** The cookie the host sets, which the client must never send back. */
        const val COOKIE = "tracker=otus-cookie-91c2"

        /** A small PNG whose bytes carry [IMAGE_MARKER]. */
        val IMAGE: ByteArray = ImageFixtures.png(4, 4) + IMAGE_MARKER.encodeToByteArray()
    }
}
