package com.otusfoss.mail.core.relay.data

import java.io.Closeable
import java.io.IOException
import java.util.concurrent.CopyOnWriteArrayList
import javax.net.ssl.SSLSocket
import kotlin.concurrent.thread

/**
 * An HTTPS image host on 127.0.0.1 with the `images` test identity (images.test). It answers every
 * request with [IMAGE] and closes, and records each request line; TCP connections count even when
 * no TLS follows.
 */
class FakeImageHost : Closeable {
    val requests = CopyOnWriteArrayList<String>()
    val connections = CopyOnWriteArrayList<Int>()

    private val server = TestTls.serverSocket("images")
    val port: Int = server.localPort

    init {
        thread(isDaemon = true, name = "fake-image-host") {
            while (!server.isClosed) {
                val socket = runCatching { server.accept() as SSLSocket }.getOrNull() ?: break
                connections += socket.port
                thread(isDaemon = true) { socket.use(::serve) }
            }
        }
    }

    private fun serve(socket: SSLSocket) {
        try {
            requests += readHead(socket.inputStream).lineSequence().first()
            val head = "HTTP/1.1 200 OK\r\nContent-Type: image/png\r\nContent-Length: ${IMAGE.size}\r\n\r\n"
            socket.outputStream.write(head.toByteArray() + IMAGE)
            socket.outputStream.flush()
        } catch (expected: IOException) {
            // The client left.
        }
    }

    override fun close() = server.close()

    companion object {
        val IMAGE = ByteArray(40_000) { (it * 31).toByte() }
    }
}
