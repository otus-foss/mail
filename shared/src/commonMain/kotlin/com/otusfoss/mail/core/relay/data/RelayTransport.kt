package com.otusfoss.mail.core.relay.data

import com.otusfoss.mail.core.relay.domain.RelayEndpoint
import com.otusfoss.mail.core.relay.domain.TunnelFailure
import io.ktor.client.HttpClient

/**
 * Opens HTTP clients whose every connection is a CONNECT tunnel through a relay, so image hosts see
 * the relay's address and the relay sees only host names, timing, and sizes; TLS with the image host
 * runs end to end inside the tunnel.
 */
interface RelayTransport {
    /**
     * Runs [block] with a session that serves one login only and is closed afterwards, so no
     * connection or tunnel of it is ever used for another login.
     */
    suspend fun <T> session(
        endpoint: RelayEndpoint,
        loginId: String,
        block: suspend (RelaySession) -> T,
    ): T
}

/**
 * One login's tunnels. [client] never follows redirects, keeps no cookies or cache, and reaches only
 * hosts named to [allow] first, on port 443. [lastFailure] tells why the latest tunnel did not open,
 * so a failed request can be told apart from a failing relay; it is null again once a tunnel opens.
 * It belongs to the whole session, not to a request, so read it only after requests made one at a
 * time: with requests in parallel, it may tell of another request's tunnel.
 */
interface RelaySession {
    val client: HttpClient

    fun allow(host: String)

    val lastFailure: TunnelFailure?
}
