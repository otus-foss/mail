package com.otusfoss.mail.core.relay.data

import android.os.Build
import com.otusfoss.mail.core.relay.domain.RelayEndpoint
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.asExecutor
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import java.io.IOException
import java.net.InetSocketAddress
import java.net.Socket
import java.security.GeneralSecurityException
import javax.net.SocketFactory
import javax.net.ssl.SNIHostName
import javax.net.ssl.SSLContext
import javax.net.ssl.SSLException
import javax.net.ssl.SSLParameters
import javax.net.ssl.SSLSocket
import javax.net.ssl.X509ExtendedTrustManager
import kotlin.coroutines.resumeWithException

/**
 * [RelayConnector] over the platform's TLS stack. Every connection gets a new [SSLContext], so no
 * session cache or ticket survives from one connection to the next and none can be resumed. It
 * offers TLS 1.3 and 1.2 with AEAD suites only, sends SNI for a host name, offers ALPN `http/1.1`
 * on Android 10 and later (earlier versions offer none, which the relay accepts), and checks the
 * relay's certificate and host name against [trust], or the system's roots when it is null. [trust]
 * is an [X509ExtendedTrustManager] because only that kind checks the host name. Connecting and the
 * handshake together end within their two timeouts. Its TCP sockets come from [sockets].
 */
class TlsRelayConnector(
    private val trust: X509ExtendedTrustManager? = null,
    private val connectTimeoutMillis: Int = DEFAULT_TIMEOUT_MILLIS,
    private val handshakeTimeoutMillis: Int = DEFAULT_TIMEOUT_MILLIS,
    private val sockets: SocketFactory = SocketFactory.getDefault(),
) : RelayConnector {
    override suspend fun connect(endpoint: RelayEndpoint): RelayConnection {
        val raw = sockets.createSocket()
        val connection =
            try {
                withTimeoutOrNull(connectTimeoutMillis.toLong() + handshakeTimeoutMillis) {
                    blockingIo(onCancel = raw::closeQuietly, onUndelivered = TlsRelayConnection::close) {
                        TlsRelayConnection(raw, handshake(raw, endpoint))
                    }
                }
            } catch (error: IOException) {
                raw.closeQuietly()
                throw RelayUnreachable("TLS to the relay failed", error)
            }
        return connection ?: throw RelayUnreachable("TLS to the relay timed out")
    }

    private fun handshake(
        raw: Socket,
        endpoint: RelayEndpoint,
    ): SSLSocket {
        val context = freshContext()
        raw.connect(InetSocketAddress(endpoint.host, endpoint.port), connectTimeoutMillis)
        raw.soTimeout = handshakeTimeoutMillis
        val socket = context.socketFactory.createSocket(raw, endpoint.host, endpoint.port, true) as SSLSocket
        try {
            socket.sslParameters = relayParameters(socket, endpoint.host)
            socket.startHandshake()
        } catch (error: IOException) {
            socket.closeQuietly()
            throw error
        }
        raw.soTimeout = 0
        return socket
    }

    /** A context of its own for one connection, so its session cache starts and stays empty for others. */
    private fun freshContext(): SSLContext =
        try {
            SSLContext.getInstance("TLS").apply { init(null, trust?.let { arrayOf(it) }, null) }
        } catch (error: GeneralSecurityException) {
            throw SSLException("TLS is not available", error)
        }

    private fun relayParameters(
        socket: SSLSocket,
        host: String,
    ): SSLParameters =
        socket.sslParameters.apply {
            protocols = socket.supportedProtocols.filter { it in PROTOCOLS }.toTypedArray()
            cipherSuites = socket.enabledCipherSuites.filter(::isAeadSuite).toTypedArray()
            endpointIdentificationAlgorithm = "HTTPS"
            sniHostName(host)?.let { serverNames = listOf(it) }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) applicationProtocols = arrayOf(HTTP_1_1)
        }

    private companion object {
        const val DEFAULT_TIMEOUT_MILLIS = 10_000
        const val HTTP_1_1 = "http/1.1"
        val PROTOCOLS = setOf("TLSv1.3", "TLSv1.2")
    }
}

/** TLS 1.3 suites, which are all AEAD, and TLS 1.2 ECDHE suites with GCM or ChaCha20-Poly1305. */
internal fun isAeadSuite(suite: String): Boolean =
    suite.startsWith("TLS_AES_") ||
        suite.startsWith("TLS_CHACHA20_") ||
        (suite.startsWith("TLS_ECDHE_") && ("_GCM_" in suite || "_CHACHA20_POLY1305_" in suite))

/** The SNI name for [host], or null for an IP literal or a name SNI cannot carry. */
private fun sniHostName(host: String): SNIHostName? =
    try {
        SNIHostName(host).takeIf { ':' !in host && !host.all { it.isDigit() || it == '.' } }
    } catch (expected: IllegalArgumentException) {
        null
    }

/**
 * An open relay connection. A cancelled read or write closes the plain [raw] socket under the TLS
 * one, which never blocks, rather than sending a TLS close alert to a relay that may not read it.
 */
private class TlsRelayConnection(
    private val raw: Socket,
    private val socket: SSLSocket,
) : RelayConnection {
    private val input = socket.inputStream
    private val output = socket.outputStream

    override suspend fun read(buffer: ByteArray): Int = blockingIo(onCancel = raw::closeQuietly) { input.read(buffer) }

    override suspend fun write(
        bytes: ByteArray,
        offset: Int,
        length: Int,
    ) = blockingIo(onCancel = raw::closeQuietly) {
        output.write(bytes, offset, length)
        output.flush()
    }

    override fun close() {
        raw.closeQuietly()
        socket.closeQuietly()
    }
}

private fun Socket.closeQuietly() {
    try {
        close()
    } catch (expected: IOException) {
        // Closing a broken connection may fail; it is closed either way.
    }
}

/**
 * Runs the blocking [block] on the IO dispatcher's threads. Cancelling the caller runs [onCancel],
 * which closes the socket [block] waits on, and returns at once instead of waiting for the thread;
 * a result that arrives after that goes to [onUndelivered], so nothing it holds stays open.
 */
private suspend fun <T> blockingIo(
    onCancel: () -> Unit,
    onUndelivered: (T) -> Unit = {},
    block: () -> T,
): T =
    suspendCancellableCoroutine { continuation ->
        continuation.invokeOnCancellation { onCancel() }
        Dispatchers.IO.asExecutor().execute {
            runCatching(block).fold(
                onSuccess = { value -> continuation.resume(value) { _, undelivered, _ -> onUndelivered(undelivered) } },
                onFailure = continuation::resumeWithException,
            )
        }
    }
