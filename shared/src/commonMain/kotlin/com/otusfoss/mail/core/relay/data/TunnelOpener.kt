package com.otusfoss.mail.core.relay.data

import com.otusfoss.mail.core.relay.domain.RelayAuth
import com.otusfoss.mail.core.relay.domain.RelayCredentials
import com.otusfoss.mail.core.relay.domain.RelayEndpoint
import com.otusfoss.mail.core.relay.domain.TunnelFailure
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.io.IOException

/** What asking a relay for a tunnel came to. */
internal sealed interface TunnelAttempt {
    /** The relay answered with success: [connection] now carries the tunnel, read through [reader]. */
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
 * `CONNECT host:443` with only `Host` and `Proxy-Authorization` (none for [RelayAuth.None]). The
 * credential is taken after the connection is up, so an unreachable relay spends no token. On 407
 * the credential is reported rejected; a Privacy Pass request is then tried once more on a new
 * connection with a new token, while a static token would only be refused again. The whole of it,
 * retry included, ends within [openTimeoutMillis], and each answer within [answerTimeoutMillis].
 */
internal class TunnelOpener(
    private val connector: RelayConnector,
    private val credentials: RelayCredentials,
    private val answerTimeoutMillis: Long,
    private val openTimeoutMillis: Long,
) {
    suspend fun open(
        endpoint: RelayEndpoint,
        target: ConnectTarget,
    ): TunnelAttempt {
        var latest: TunnelAttempt? = null
        val finished =
            withTimeoutOrNull(openTimeoutMillis) {
                val first = attempt(endpoint, target)
                latest = first
                val retry = first is TunnelAttempt.Failed && first.rejected && endpoint.auth == RelayAuth.PrivacyPass
                val result = if (retry) attempt(endpoint, target) else first
                latest = result
                result
            }
        // The deadline can pass just as a tunnel opened; that tunnel is closed, not leaked.
        val late = latest
        if (finished == null && late is TunnelAttempt.Opened) late.connection.close()
        return finished ?: TunnelAttempt.Failed(TunnelFailure.Unreachable)
    }

    private suspend fun attempt(
        endpoint: RelayEndpoint,
        target: ConnectTarget,
    ): TunnelAttempt {
        val connection = connectOrNull(endpoint) ?: return TunnelAttempt.Failed(TunnelFailure.Unreachable)
        var attempt: TunnelAttempt = TunnelAttempt.Failed(TunnelFailure.Unauthorized)
        try {
            val anonymous = endpoint.auth == RelayAuth.None
            val credential = if (anonymous) null else credentials.next(endpoint)?.takeIf(::isHeaderValue)
            if (anonymous || credential != null) attempt = exchange(connection, target, credential)
            val rejected = attempt is TunnelAttempt.Failed && attempt.rejected
            if (rejected && credential != null) credentials.rejected(endpoint, credential)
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

    /** Sends the CONNECT, with `Proxy-Authorization` when there is a [credential], and reads the answer. */
    private suspend fun exchange(
        connection: RelayConnection,
        target: ConnectTarget,
        credential: String?,
    ): TunnelAttempt {
        val request =
            buildString {
                append("CONNECT ${target.authority} HTTP/1.1\r\n")
                append("Host: ${target.authority}\r\n")
                if (credential != null) append("Proxy-Authorization: $credential\r\n")
                append("\r\n")
            }
        val reader = ByteReader(connection::read)
        return when (val status = answerStatus(connection, reader, request)) {
            null -> TunnelAttempt.Failed(TunnelFailure.Unreachable)
            in SUCCESS -> TunnelAttempt.Opened(connection, reader)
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
            withTimeoutOrNull(answerTimeoutMillis) {
                connection.write(request.encodeToByteArray())
                reader.readFinalHead(MAX_ANSWER_HEAD_BYTES).status
            }
        } catch (expected: IOException) {
            null
        }
}

/**
 * What a relay's refusal of a CONNECT means for the app. A 400 or a status the protocol does not
 * list means the relay broke the protocol, which counts as unreachable.
 */
internal fun tunnelFailure(status: Int): TunnelFailure =
    when (status) {
        FORBIDDEN -> TunnelFailure.Forbidden
        PROXY_AUTHENTICATION_REQUIRED -> TunnelFailure.Unauthorized
        TOO_MANY_REQUESTS, SERVICE_UNAVAILABLE -> TunnelFailure.Busy
        BAD_GATEWAY, GATEWAY_TIMEOUT -> TunnelFailure.Upstream
        else -> TunnelFailure.Unreachable
    }

/** A value that cannot split the request head: printable ASCII and spaces only. */
private fun isHeaderValue(value: String): Boolean = value.all { it.code in HEADER_VALUE_CHARS }

private const val FIRST_HEADER_CHAR = 0x20
private const val LAST_HEADER_CHAR = 0x7e
private val HEADER_VALUE_CHARS = FIRST_HEADER_CHAR..LAST_HEADER_CHAR
private const val MAX_ANSWER_HEAD_BYTES = 8 * 1024

/** Any 2xx answer to a CONNECT opens the tunnel (RFC 9110, section 9.3.6). */
private val SUCCESS = OK..LAST_SUCCESS
private const val OK = 200
private const val LAST_SUCCESS = 299
private const val FORBIDDEN = 403
private const val PROXY_AUTHENTICATION_REQUIRED = 407
private const val TOO_MANY_REQUESTS = 429
private const val BAD_GATEWAY = 502
private const val SERVICE_UNAVAILABLE = 503
private const val GATEWAY_TIMEOUT = 504
