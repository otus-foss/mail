package com.otusfoss.mail.core.relay.data

import java.io.ByteArrayOutputStream
import java.io.Closeable
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.net.InetAddress
import java.net.Socket
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicInteger
import javax.net.ssl.SSLSocket
import kotlin.concurrent.thread

/** One request a [FakeRelay] read, and what its TLS connection negotiated. */
class RecordedRequest(
    val requestLine: String,
    val headers: List<Pair<String, String>>,
    val alpn: String?,
    val protocol: String,
)

/**
 * A relay on 127.0.0.1 that follows the protocol's CONNECT rules over TLS with the `relay` test
 * identity: it records each request head, answers [decide]'s status, and after 200 checks that the
 * first bytes start a TLS handshake record before it pipes them to the image host on [imagePort],
 * whatever host the CONNECT named, keeping every byte it pipes in [piped]. `GET /healthz` answers
 * `ok`.
 */
class FakeRelay(
    private val imagePort: Int,
    identity: String = "relay",
) : Closeable {
    val fullHandshakes = AtomicInteger()
    val requests = CopyOnWriteArrayList<RecordedRequest>()
    val notTls = AtomicInteger()

    /** The tunnels piped through to the image host. */
    val tunnels = AtomicInteger()

    @Volatile
    var decide: (RecordedRequest) -> Int = { OK }

    private val pipedBytes = ByteArrayOutputStream()

    /** Every byte piped through a tunnel so far, both ways, as the relay saw it. */
    val piped: ByteArray get() = synchronized(pipedBytes) { pipedBytes.toByteArray() }

    private val server = TestTls.serverSocket(identity, fullHandshakes)
    val port: Int = server.localPort
    val isOpen: Boolean get() = !server.isClosed

    init {
        thread(isDaemon = true, name = "fake-relay") {
            while (!server.isClosed) {
                val socket = runCatching { server.accept() as SSLSocket }.getOrNull() ?: break
                thread(isDaemon = true) { socket.use(::serve) }
            }
        }
    }

    private fun serve(socket: SSLSocket) {
        try {
            socket.startHandshake()
            val input = socket.inputStream
            val lines = readHead(input).split("\r\n")
            val headers = lines.drop(1).map { it.substringBefore(':') to it.substringAfter(':').trim() }
            val request = RecordedRequest(lines.first(), headers, socket.applicationProtocol, socket.session.protocol)
            requests += request
            if (request.requestLine == "GET /healthz HTTP/1.1") return answer(socket.outputStream, "200 OK", "ok")
            val status = decide(request)
            answer(socket.outputStream, "$status Status", "")
            if (status == OK) tunnel(socket, input)
        } catch (expected: IOException) {
            // The client left.
        }
    }

    private fun tunnel(
        socket: SSLSocket,
        input: InputStream,
    ) {
        val first = input.readNBytes(2)
        if (first.size < 2 || first[0] != TLS_HANDSHAKE || first[1] != TLS_MAJOR) {
            notTls.incrementAndGet()
            return
        }
        tunnels.incrementAndGet()
        Socket(LOOPBACK, imagePort).use { upstream ->
            val toHost = upstream.outputStream.recorded()
            toHost.write(first)
            val back = thread(isDaemon = true) { copy(upstream.inputStream, socket.outputStream.recorded()) }
            copy(input, toHost)
            back.join(JOIN_MILLIS)
        }
    }

    /** This stream, keeping a copy of what goes through it in [piped]. */
    private fun OutputStream.recorded(): OutputStream =
        object : OutputStream() {
            override fun write(byte: Int) {
                synchronized(pipedBytes) { pipedBytes.write(byte) }
                this@recorded.write(byte)
            }

            override fun write(
                bytes: ByteArray,
                offset: Int,
                length: Int,
            ) {
                synchronized(pipedBytes) { pipedBytes.write(bytes, offset, length) }
                this@recorded.write(bytes, offset, length)
            }

            override fun flush() = this@recorded.flush()

            override fun close() = this@recorded.close()
        }

    override fun close() = server.close()

    companion object {
        const val OK = 200
        private const val JOIN_MILLIS = 5_000L
        private const val TLS_HANDSHAKE: Byte = 0x16
        private const val TLS_MAJOR: Byte = 0x03
        val LOOPBACK: InetAddress = InetAddress.getByName("127.0.0.1")
    }
}

/** The head up to the blank line, without it; fails past 8 KiB like the real relay. */
fun readHead(input: InputStream): String {
    val head = ByteArrayOutputStream()
    while (!head.toString(Charsets.ISO_8859_1).endsWith("\r\n\r\n")) {
        val byte = input.read()
        if (byte < 0 || head.size() > 8 * 1024) throw IOException("No head")
        head.write(byte)
    }
    return head.toString(Charsets.ISO_8859_1).removeSuffix("\r\n\r\n")
}

private fun answer(
    output: OutputStream,
    status: String,
    body: String,
) {
    output.write("HTTP/1.1 $status\r\nContent-Length: ${body.length}\r\n\r\n$body".toByteArray())
    output.flush()
}

/** Copies until either side closes, then closes [to] so the other direction ends too. */
fun copy(
    from: InputStream,
    to: OutputStream,
) {
    try {
        from.copyTo(to.flushing())
    } catch (expected: IOException) {
        // Either side closed.
    } finally {
        runCatching { to.close() }
    }
}

private fun OutputStream.flushing(): OutputStream =
    object : OutputStream() {
        override fun write(byte: Int) {
            this@flushing.write(byte)
            this@flushing.flush()
        }

        override fun write(
            bytes: ByteArray,
            offset: Int,
            length: Int,
        ) {
            this@flushing.write(bytes, offset, length)
            this@flushing.flush()
        }
    }
