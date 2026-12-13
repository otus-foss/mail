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
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.launch
import kotlinx.coroutines.supervisorScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.io.IOException

/**
 * The local side of one session's tunnels: a proxy on 127.0.0.1 that takes `CONNECT host:443` from
 * the session's HTTP client and answers it with a tunnel through the relay. It refuses a CONNECT
 * without [authorization] (when the client can send one), to a port other than 443, or to a host
 * that [gate] does not admit. It never reaches a host itself, so nothing falls back to a direct
 * connection. Host names, credentials, and the secret are never logged.
 *
 * Without [authorization], any local process that finds the port could ask, so the bridge then
 * answers a host it does not allow exactly as it answers a failed tunnel, and [gate] caps the
 * tunnels of the whole session.
 */
internal class LoopbackBridge(
    private val endpoint: RelayEndpoint,
    private val opener: TunnelOpener,
    private val limits: BridgeLimits,
    private val authorization: String?,
    private val gate: TunnelGate,
) {
    private val tunnels = Semaphore(limits.maxTunnels)
    private val heads = Semaphore(limits.maxPendingHeads)

    /**
     * Accepts local connections until cancelled or until the listener fails. Each is handled on its
     * own: one that breaks, for any reason, ends alone and is closed. Connections beyond
     * [BridgeLimits.maxPendingHeads] that are still sending their head are closed at once.
     */
    suspend fun serve(server: ServerSocket) {
        val ignoreFailure = CoroutineExceptionHandler { _, _ -> }
        supervisorScope {
            while (true) {
                val socket = acceptOrNull(server) ?: break
                // Closes the socket also when the handler never starts because the session ended.
                launch(ignoreFailure) { handle(socket) }.invokeOnCompletion { socket.close() }
            }
        }
    }

    private suspend fun handle(socket: Socket) {
        val input = socket.openReadChannel()
        val output = socket.openWriteChannel()
        val reader = ByteReader { input.readAvailable(it) }
        if (!heads.tryAcquire()) return
        val head =
            try {
                readHead(reader)
            } finally {
                heads.release()
            }
        val target = head?.let { connectTarget(it.startLine) }
        val refusal = refusal(head, target)
        if (refusal != null || target == null) output.answer(refusal ?: BAD_REQUEST) else queue(target, reader, output)
    }

    /** Waits for a free tunnel, at most [BridgeLimits.queueTimeoutMillis], and opens one. */
    private suspend fun queue(
        target: ConnectTarget,
        reader: ByteReader,
        output: ByteWriteChannel,
    ) {
        val admitted = withTimeoutOrNull(limits.queueTimeoutMillis) { tunnels.acquire() } != null
        if (!admitted) return refuseBusy(output)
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
            target.port != HTTPS_PORT || !gate.admits(target.host) -> refuseHost()
            else -> null
        }

    /**
     * A host or port the session does not allow. With the secret, the client is the session's own,
     * so it learns why; without, it gets what a failed tunnel gets, so no process learns the list.
     */
    private fun refuseHost(): String {
        if (authorization == null) return BAD_GATEWAY
        gate.report(TunnelFailure.Forbidden)
        return FORBIDDEN
    }

    private suspend fun refuseBusy(output: ByteWriteChannel) {
        if (authorization != null) gate.report(TunnelFailure.Busy)
        output.answer(BUSY)
    }

    private suspend fun tunnel(
        target: ConnectTarget,
        client: ByteReader,
        output: ByteWriteChannel,
    ) {
        when (val attempt = opener.open(endpoint, target)) {
            is TunnelAttempt.Failed -> refuseFailed(attempt.failure, output)
            is TunnelAttempt.Opened -> pipeThrough(attempt, client, output)
        }
    }

    private suspend fun refuseFailed(
        failure: TunnelFailure,
        output: ByteWriteChannel,
    ) {
        gate.report(failure)
        output.answer(BAD_GATEWAY)
    }

    private suspend fun pipeThrough(
        tunnel: TunnelAttempt.Opened,
        client: ByteReader,
        output: ByteWriteChannel,
    ) {
        gate.report(null)
        try {
            output.answer(ESTABLISHED)
            withTimeoutOrNull(limits.tunnelLifetimeMillis) {
                pipe(client, output, tunnel, limits.maxTunnelBytes, limits.drainMillis)
            }
        } finally {
            tunnel.connection.close()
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

/** The next local connection, or null once the listener fails or closes. */
private suspend fun acceptOrNull(server: ServerSocket): Socket? =
    try {
        server.accept()
    } catch (expected: IOException) {
        null
    }

/** Writes [status] to the client, which may already have left. */
private suspend fun ByteWriteChannel.answer(status: String) {
    try {
        writeFully(status.encodeToByteArray())
        flush()
    } catch (expected: IOException) {
        // The client already left; there is no one to tell.
    }
}

/**
 * What a session lets its bridge do: which hosts it [admits], each of which also counts against the
 * session's tunnel cap, and where each tunnel's outcome is [report]ed.
 */
internal interface TunnelGate {
    fun admits(host: String): Boolean

    fun report(outcome: TunnelFailure?)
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
