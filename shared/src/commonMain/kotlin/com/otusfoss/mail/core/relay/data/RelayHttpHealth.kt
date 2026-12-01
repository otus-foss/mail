package com.otusfoss.mail.core.relay.data

import com.otusfoss.mail.core.relay.domain.RelayAuth
import com.otusfoss.mail.core.relay.domain.RelayEndpoint
import com.otusfoss.mail.core.relay.domain.RelayHealth
import com.otusfoss.mail.core.relay.domain.RelayHealthResult
import com.otusfoss.mail.core.settings.domain.parseRelayUrl
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

/**
 * Settings' Test connection: one `GET /healthz` to the relay itself, which answers `200` with the
 * body `ok` while it accepts tunnels. It goes through [http], so each test is a new TLS connection
 * that keeps no cookies, cache, or resumed session, follows no redirect, and carries no token or
 * other credentials. It reads at most [MAX_RESPONSE_BYTES] of the answer and gives up after
 * [timeout]. A server whose answer is longer than that, such as a large web page, counts as
 * unreachable, since [RelayHttp] does not tell the two apart.
 */
class RelayHttpHealth(
    private val http: RelayHttp,
    private val timeout: Duration = 5.seconds,
) : RelayHealth {
    override suspend fun check(url: String): RelayHealthResult {
        val relay = parseRelayUrl(url) ?: return RelayHealthResult.Unreachable
        val endpoint = RelayEndpoint(relay.host, relay.port, RelayAuth.None)
        return try {
            withTimeoutOrNull(timeout) { verdict(http.exchange(endpoint, HealthRequest, MAX_RESPONSE_BYTES)) }
                ?: RelayHealthResult.Unreachable
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            // Whatever the platform's TLS or sockets throw, the test only says the relay did not answer.
            RelayHealthResult.Unreachable
        }
    }

    private fun verdict(response: RelayResponse): RelayHealthResult {
        val ok =
            response.status == OK_STATUS &&
                response.body.size <= MAX_BODY_BYTES &&
                response.body.decodeToString().trim() == "ok"
        return if (ok) RelayHealthResult.Reachable else RelayHealthResult.NotARelay
    }

    private companion object {
        val HealthRequest = RelayRequest("GET", "/healthz")
        const val OK_STATUS = 200

        // Room for `ok` with a line ending; a longer body is not a relay's.
        const val MAX_BODY_BYTES = 16

        // Head and body together: enough for another server's short answer, so it reads as not a relay.
        const val MAX_RESPONSE_BYTES = 64 * 1024
    }
}
