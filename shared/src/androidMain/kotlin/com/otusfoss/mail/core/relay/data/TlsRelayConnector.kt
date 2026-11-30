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
import javax.net.ssl.SNIHostName
import javax.net.ssl.SSLContext
import javax.net.ssl.SSLException
import javax.net.ssl.SSLParameters
import javax.net.ssl.SSLSocket
import javax.net.ssl.X509TrustManager

/**
 * [RelayConnector] over the platform's TLS stack. Every connection gets a new [SSLContext], so no
 * session cache or ticket survives from one connection to the next and none can be resumed. It
 * offers TLS 1.3 and 1.2 with AEAD suites only, sends SNI for a host name, offers ALPN `http/1.1`
 * on Android 10 and later (earlier versions offer none, which the relay accepts), and checks the
 * relay's certificate and host name against [trust], or the system's roots when it is null. A
 * custom [trust] must be an `X509ExtendedTrustManager` for the host name check to apply, as the ones
 * a `TrustManagerFactory` makes are.
 */
class TlsRelayConnector(
    private val trust: X509TrustManager? = null,
    private val connectTimeoutMillis: Int = DEFAULT_TIMEOUT_MILLIS,
    private val handshakeTimeoutMillis: Int = DEFAULT_TIMEOUT_MILLIS,
) : RelayConnector {
    override suspend fun connect(endpoint: RelayEndpoint): RelayConnection {
        val raw = Socket()
        val socket =
            try {
                withTimeoutOrNull(connectTimeoutMillis.toLong() + handshakeTimeoutMillis) {
                    blockingIo(onCancel = raw::closeQuietly) { handshake(raw, endpoint) }
                }
            } catch (error: IOException) {
                raw.closeQuietly()
                throw RelayUnreachable("TLS to the relay failed", error)
            }
        return TlsRelayConnection(socket ?: throw RelayUnreachable("TLS to the relay timed out"))
    }

    private fun handshake(
        raw: Socket,
        endpoint: RelayEndpoint,
    ): SSLSocket {
        val context = freshContext()
        raw.connect(InetSocketAddress(endpoint.host, endpoint.port), connectTimeoutMillis)
        raw.soTimeout = handshakeTimeoutMillis
        val socket = context.socketFactory.createSocket(raw, endpoint.host, endpoint.port, true) as SSLSocket
        socket.sslParameters = relayParameters(socket, endpoint.host)
        socket.startHandshake()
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

private class TlsRelayConnection(
    private val socket: SSLSocket,
) : RelayConnection {
    private val input = socket.inputStream
    private val output = socket.outputStream

    override suspend fun read(buffer: ByteArray): Int = blockingIo(onCancel = ::close) { input.read(buffer) }

    override suspend fun write(
        bytes: ByteArray,
        offset: Int,
        length: Int,
    ) = blockingIo(onCancel = ::close) {
        output.write(bytes, offset, length)
        output.flush()
    }

    override fun close() = socket.closeQuietly()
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
 * which closes the socket [block] waits on, and returns at once instead of waiting for the thread.
 */
private suspend fun <T> blockingIo(
    onCancel: () -> Unit,
    block: () -> T,
): T =
    suspendCancellableCoroutine { continuation ->
        continuation.invokeOnCancellation { onCancel() }
        Dispatchers.IO.asExecutor().execute { continuation.resumeWith(runCatching(block)) }
    }
