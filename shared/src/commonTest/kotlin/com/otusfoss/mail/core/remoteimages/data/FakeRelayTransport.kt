package com.otusfoss.mail.core.remoteimages.data

import com.otusfoss.mail.core.relay.data.RelaySession
import com.otusfoss.mail.core.relay.data.RelayTransport
import com.otusfoss.mail.core.relay.domain.RelayEndpoint
import com.otusfoss.mail.core.relay.domain.TunnelFailure
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.MockRequestHandleScope
import io.ktor.client.request.HttpRequestData
import io.ktor.client.request.HttpResponseData

/**
 * A relay whose sessions answer every request with [answer], through a client that, like the real
 * one, never follows redirects, unless [followsRedirects] makes it misbehave. It records each
 * session's login, each allowed host, each request, and each request to a host its session had not
 * allowed first.
 */
internal class FakeRelayTransport(
    private val followsRedirects: Boolean = false,
    private val answer: suspend MockRequestHandleScope.(HttpRequestData, FakeRelayTransport) -> HttpResponseData,
) : RelayTransport {
    val logins = mutableListOf<String>()
    val allowed = mutableListOf<String>()
    val requests = mutableListOf<HttpRequestData>()
    val unallowed = mutableListOf<String>()

    /** What the session reports as its latest tunnel failure. */
    var tunnelFailure: TunnelFailure? = null

    /** Makes opening a session throw, as when the bridge cannot start. */
    var sessionFails = false

    private var sessionHosts = mutableSetOf<String>()

    private val engine =
        MockEngine { request ->
            if (request.url.host !in sessionHosts) unallowed += request.url.host
            requests += request
            answer(request, this@FakeRelayTransport)
        }

    override suspend fun <T> session(
        endpoint: RelayEndpoint,
        loginId: String,
        block: suspend (RelaySession) -> T,
    ): T {
        check(!sessionFails) { "bridge did not start" }
        logins += loginId
        sessionHosts = mutableSetOf()
        val hosts = sessionHosts
        val client = HttpClient(engine) { followRedirects = followsRedirects }
        return client.use { http ->
            block(
                object : RelaySession {
                    override val client: HttpClient = http

                    override fun allow(host: String) {
                        allowed += host
                        hosts += host
                    }

                    override val lastFailure: TunnelFailure? get() = tunnelFailure
                },
            )
        }
    }
}
