package com.otusfoss.mail.core.relay.data

import com.otusfoss.mail.core.relay.domain.RelayAuth
import com.otusfoss.mail.core.relay.domain.RelayCredentials
import com.otusfoss.mail.core.relay.domain.RelayEndpoint
import com.otusfoss.mail.core.relay.domain.TunnelFailure
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.withTimeout
import kotlinx.io.IOException

/** What asking a relay for a tunnel came to. */
internal sealed interface TunnelAttempt {
    /** The relay answered 200: [connection] now carries the tunnel, read through [reader]. */
    class Opened(
        val connection: RelayConnection,
        val reader: ByteReader,
    ) : TunnelAttempt

    /** No tunnel; [rejected] when the relay answered 407 to the credential. */
    class Failed(
        val failure: TunnelFailure,
        val rejected: Boolean = false,
    ) : TunnelAttempt
}

/**
 * Asks a relay for one tunnel, as the protocol's "Opening a tunnel" says: a new connection, then
 * `CONNECT host:443` with only `Host` and `Proxy-Authorization`. The credential is taken after the
 * connection is up, so an unreachable relay spends no token. On 407 the credential is reported
 * rejected and the request is tried once more on a new connection with a new credential.
 */
internal class TunnelOpener(
    private val connector: RelayConnector,
    private val credentials: RelayCredentials,
    private val answerTimeoutMillis: Long,
) {
    suspend fun open(
        endpoint: RelayEndpoint,
        target: ConnectTarget,
    ): TunnelAttempt {
        val first = attempt(endpoint, target)
        val retry = first is TunnelAttempt.Failed && first.rejected && endpoint.auth != RelayAuth.None
        return if (retry) attempt(endpoint, target) else first
    }

    private suspend fun attempt(
        endpoint: RelayEndpoint,
        target: ConnectTarget,
    ): TunnelAttempt {
        val connection = connectOrNull(endpoint) ?: return TunnelAttempt.Failed(TunnelFailure.Unreachable)
        var attempt: TunnelAttempt = TunnelAttempt.Failed(TunnelFailure.Unauthorized)
        try {
            val credential = credential(endpoint)?.takeIf { value -> value.all { it.code in HEADER_VALUE_CHARS } }
            if (credential != null) attempt = exchange(connection, target, credential)
            val rejected = attempt is TunnelAttempt.Failed && attempt.rejected
            if (rejected && !credential.isNullOrEmpty()) credentials.rejected(endpoint, credential)
        } finally {
            if (attempt !is TunnelAttempt.Opened) connection.close()
        }
        return attempt
    }

    private suspend fun connectOrNull(endpoint: RelayEndpoint): RelayConnection? =
        try {
            connector.connect(endpoint)
        } catch (expected: RelayUnreachable) {
            null
        }

    /** The `Proxy-Authorization` value, empty for a relay without authentication, null when none is left. */
    private suspend fun credential(endpoint: RelayEndpoint): String? =
        when (endpoint.auth) {
            RelayAuth.None -> ""
            else -> credentials.next(endpoint)
        }

    private suspend fun exchange(
        connection: RelayConnection,
        target: ConnectTarget,
        credential: String,
    ): TunnelAttempt {
        val request =
            buildString {
                append("CONNECT ${target.authority} HTTP/1.1\r\n")
                append("Host: ${target.authority}\r\n")
                if (credential.isNotEmpty()) append("Proxy-Authorization: $credential\r\n")
                append("\r\n")
            }
        val reader = ByteReader(connection::read)
        return when (val status = answerStatus(connection, reader, request)) {
            null -> TunnelAttempt.Failed(TunnelFailure.Unreachable)
            OK -> TunnelAttempt.Opened(connection, reader)
            else -> TunnelAttempt.Failed(tunnelFailure(status), rejected = status == PROXY_AUTHENTICATION_REQUIRED)
        }
    }

    /** The relay's status for [request], or null when it broke off, timed out, or spoke no HTTP/1.1. */
    private suspend fun answerStatus(
        connection: RelayConnection,
        reader: ByteReader,
        request: String,
    ): Int? =
        try {
            withTimeout(answerTimeoutMillis) {
                connection.write(request.encodeToByteArray())
                statusCode(reader.readHead(MAX_ANSWER_HEAD_BYTES).startLine)
            }
        } catch (expected: TimeoutCancellationException) {
            null
        } catch (expected: IOException) {
            null
        }
}

/** What a relay's refusal of a CONNECT means for the app. */
internal fun tunnelFailure(status: Int): TunnelFailure =
    when (status) {
        FORBIDDEN -> TunnelFailure.Forbidden

        PROXY_AUTHENTICATION_REQUIRED -> TunnelFailure.Unauthorized

        TOO_MANY_REQUESTS, SERVICE_UNAVAILABLE -> TunnelFailure.Busy

        BAD_GATEWAY, GATEWAY_TIMEOUT -> TunnelFailure.Upstream

        // 400 or anything the protocol does not list: the relay broke the protocol.
        else -> TunnelFailure.Unreachable
    }

private const val FIRST_HEADER_CHAR = 0x20
private const val LAST_HEADER_CHAR = 0x7e
private val HEADER_VALUE_CHARS = FIRST_HEADER_CHAR..LAST_HEADER_CHAR
private const val MAX_ANSWER_HEAD_BYTES = 8 * 1024
private const val OK = 200
private const val FORBIDDEN = 403
private const val PROXY_AUTHENTICATION_REQUIRED = 407
private const val TOO_MANY_REQUESTS = 429
private const val BAD_GATEWAY = 502
private const val SERVICE_UNAVAILABLE = 503
private const val GATEWAY_TIMEOUT = 504
