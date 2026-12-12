package com.otusfoss.mail.core.relay.data

import com.otusfoss.mail.core.relay.domain.RelayHealth
import com.otusfoss.mail.core.relay.domain.RelayHealthResult
import com.otusfoss.mail.core.settings.domain.RelayAddress
import com.otusfoss.mail.core.settings.domain.parseRelayUrl
import io.ktor.client.HttpClient
import io.ktor.client.request.prepareGet
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsChannel
import io.ktor.http.HttpStatusCode
import io.ktor.utils.io.readBuffer
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.io.IOException
import kotlinx.io.readByteArray
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

/**
 * Settings' Test connection: one `GET /healthz` to the relay's own origin, which answers `200`
 * with the body `ok` while it accepts tunnels. This request goes to the relay itself, never to an
 * image host, so it uses the plain [client] rather than a tunnel. It sends no cookies, token, or
 * other credentials, follows no redirect, reads only the first bytes of the answer, and gives up
 * after [timeout].
 */
class KtorRelayHealth(
    client: HttpClient,
    private val timeout: Duration = 5.seconds,
) : RelayHealth {
    private val http =
        client.config {
            followRedirects = false
            expectSuccess = false
        }

    override suspend fun check(url: String): RelayHealthResult {
        val address = parseRelayUrl(url) ?: return RelayHealthResult.Unreachable
        return withTimeoutOrNull(timeout) { answer(address) } ?: RelayHealthResult.Unreachable
    }

    private suspend fun answer(address: RelayAddress): RelayHealthResult =
        try {
            http.prepareGet("${address.url}$HEALTH_PATH").execute { response ->
                if (response.saysOk()) RelayHealthResult.Reachable else RelayHealthResult.NotARelay
            }
        } catch (expected: IOException) {
            RelayHealthResult.Unreachable
        } catch (expected: IllegalArgumentException) {
            // The HTTP engine refused to build a request for this address.
            RelayHealthResult.Unreachable
        }

    private suspend fun HttpResponse.saysOk(): Boolean =
        status == HttpStatusCode.OK &&
            bodyAsChannel()
                .readBuffer(MAX_BODY_BYTES)
                .readByteArray()
                .decodeToString()
                .trim() == "ok"

    private companion object {
        const val HEALTH_PATH = "/healthz"

        // Room for `ok` with a line ending; a longer body is not a relay's.
        const val MAX_BODY_BYTES = 16L
    }
}
