package com.otusfoss.mail.core.relay.data

import com.otusfoss.mail.core.relay.domain.RelayEndpoint
import com.otusfoss.mail.core.relay.domain.TunnelFailure
import io.ktor.network.sockets.ServerSocket
import io.ktor.network.sockets.Socket
import io.ktor.network.sockets.openReadChannel
import io.ktor.network.sockets.openWriteChannel
import io.ktor.utils.io.ByteWriteChannel
import io.ktor.utils.io.readAvailable
import io.ktor.utils.io.writeFully
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.io.IOException

/**
 * The local side of one session's tunnels: a proxy on 127.0.0.1 that takes `CONNECT host:443` from
 * the session's HTTP client and answers it with a tunnel through the relay. It refuses a CONNECT
 * without [authorization] (when the client can send one), to a port other than 443, or to a host
 * that [allowed] refuses. It never reaches a host itself, so nothing falls back to a direct
 * connection. Each tunnel's outcome goes to [report]. Host names, credentials, and the secret are
 * never logged.
 */
internal class LoopbackBridge(
    private val endpoint: RelayEndpoint,
    private val opener: TunnelOpener,
    private val limits: BridgeLimits,
    private val authorization: String?,
    private val allowed: (String) -> Boolean,
    private val report: (TunnelFailure?) -> Unit,
) {
    private val tunnels = Semaphore(limits.maxTunnels)

    /** Accepts local connections until cancelled, each handled on its own; one that breaks ends alone. */
    suspend fun serve(server: ServerSocket) {
        coroutineScope {
            while (true) {
                val socket = server.accept()
                launch { socket.use { handleQuietly(it) } }
            }
        }
    }

    private suspend fun handleQuietly(socket: Socket) {
        try {
            handle(socket)
        } catch (expected: IOException) {
            // The local client or the relay broke the connection; the client sees it closed.
        }
    }

    private suspend fun handle(socket: Socket) {
        val input = socket.openReadChannel()
        val output = socket.openWriteChannel()
        val reader = ByteReader { input.readAvailable(it) }
        val head = readHead(reader)
        val target = head?.let { connectTarget(it.startLine) }
        val refusal = refusal(head, target)
        if (refusal != null || target == null) return output.answer(refusal ?: BAD_REQUEST)
        val admitted = withTimeoutOrNull(limits.queueTimeoutMillis) { tunnels.acquire() } != null
        if (!admitted) return output.answer(BUSY)
        try {
            tunnel(target, reader, output)
        } finally {
            tunnels.release()
        }
    }

    /** The CONNECT head, or null when the client sent too much, too slowly, or no HTTP/1.1. */
    private suspend fun readHead(reader: ByteReader): HttpHead? =
        try {
            withTimeoutOrNull(limits.headTimeoutMillis) { reader.readHead(MAX_HEAD_BYTES) }
        } catch (expected: IOException) {
            null
        }

    /** The answer that refuses this CONNECT, or null when the bridge takes it. */
    private fun refusal(
        head: HttpHead?,
        target: ConnectTarget?,
    ): String? =
        when {
            head == null || target == null -> BAD_REQUEST
            authorization != null && !sameSecret(head.values(PROXY_AUTHORIZATION), authorization) -> AUTH_REQUIRED
            target.port != HTTPS_PORT || !allowed(target.host) -> FORBIDDEN
            else -> null
        }

    private suspend fun tunnel(
        target: ConnectTarget,
        client: ByteReader,
        output: ByteWriteChannel,
    ) {
        when (val attempt = opener.open(endpoint, target)) {
            is TunnelAttempt.Failed -> {
                report(attempt.failure)
                output.answer(BAD_GATEWAY)
            }

            is TunnelAttempt.Opened -> {
                report(null)
                try {
                    output.answer(ESTABLISHED)
                    withTimeoutOrNull(limits.tunnelLifetimeMillis) {
                        pipe(client, output, attempt, limits.maxTunnelBytes)
                    }
                } finally {
                    attempt.connection.close()
                }
            }
        }
    }

    private suspend fun ByteWriteChannel.answer(status: String) {
        try {
            writeFully(status.encodeToByteArray())
            flush()
        } catch (expected: IOException) {
            // The client already left; there is no one to tell.
        }
    }

    private companion object {
        const val MAX_HEAD_BYTES = 8 * 1024
        const val HTTPS_PORT = 443
        const val PROXY_AUTHORIZATION = "Proxy-Authorization"
        const val ESTABLISHED = "HTTP/1.1 200 Connection established\r\n\r\n"
        const val CLOSE = "Content-Length: 0\r\nConnection: close\r\n\r\n"
        const val BAD_REQUEST = "HTTP/1.1 400 Bad Request\r\n$CLOSE"
        const val CHALLENGE = "Proxy-Authenticate: Basic realm=\"otus\"\r\n"
        const val AUTH_REQUIRED = "HTTP/1.1 407 Proxy Authentication Required\r\n$CHALLENGE$CLOSE"
        const val FORBIDDEN = "HTTP/1.1 403 Forbidden\r\n$CLOSE"
        const val BAD_GATEWAY = "HTTP/1.1 502 Bad Gateway\r\n$CLOSE"
        const val BUSY = "HTTP/1.1 503 Service Unavailable\r\n$CLOSE"
    }
}

/** Whether [values] is exactly one header equal to [expected], compared in constant time. */
internal fun sameSecret(
    values: List<String>,
    expected: String,
): Boolean {
    val value = values.singleOrNull()?.encodeToByteArray() ?: ByteArray(0)
    val wanted = expected.encodeToByteArray()
    // The length is public: every session's value has the same one.
    if (values.size != 1 || value.size != wanted.size) return false
    val difference = value.indices.fold(0) { bits, index -> bits or (value[index].toInt() xor wanted[index].toInt()) }
    return difference == 0
}
