package com.otusfoss.mail.core.relay.data

import io.ktor.client.HttpClient

/**
 * Builds the [HttpClient] a relay session hands out: one that sends every request through the
 * session's loopback bridge as an HTTP proxy, follows no redirect, and keeps no cookies or cache.
 */
interface BridgeClients {
    /**
     * Whether the clients send [BridgeAddress.proxyAuthorization] with each CONNECT. When they do,
     * the bridge refuses every CONNECT without it; when the platform's HTTP stack cannot send it,
     * the bridge relies on its random port, its allow-list, and its short life instead.
     */
    val sendsProxyAuthorization: Boolean

    /** A new client for one session's bridge. The session closes it when it ends. */
    fun client(bridge: BridgeAddress): HttpClient
}

/** Where a session's bridge listens on 127.0.0.1, and the `Proxy-Authorization` value it expects. */
class BridgeAddress(
    val port: Int,
    val proxyAuthorization: String,
) {
    override fun toString(): String = "BridgeAddress(127.0.0.1:$port)"

    companion object {
        /** The IPv4 loopback address the bridge binds, never a wildcard address. */
        const val HOST: String = "127.0.0.1"
    }
}

/** Limits of one session's bridge. The defaults follow the relay's own limits. */
class BridgeLimits(
    /** How long a local client may take to send its CONNECT head. */
    val headTimeoutMillis: Long = 10_000,
    /** How long the relay may take to answer a CONNECT; it gives up on the image host after 10 s. */
    val relayAnswerTimeoutMillis: Long = 20_000,
    /** How long a tunnel lives, as long as the relay lets it. */
    val tunnelLifetimeMillis: Long = 60_000,
    /** Tunnels open at once; further CONNECTs wait for one to end. */
    val maxTunnels: Int = 4,
    /** How long a CONNECT waits for a free tunnel before the bridge answers 503. */
    val queueTimeoutMillis: Long = 10_000,
    /** Bytes per tunnel and direction, as many as the relay allows in both together. */
    val maxTunnelBytes: Long = RELAY_TUNNEL_BYTES,
    /**
     * How long opening one tunnel may take in all: connection, credential, answer, and a retry after
     * 407. The client gives up on a CONNECT answer after as long.
     */
    val openTimeoutMillis: Long = 30_000,
    /** How long one direction may still run after the other ended cleanly. */
    val drainMillis: Long = 15_000,
    /** Local connections that may be sending their CONNECT head at once; more are closed at once. */
    val maxPendingHeads: Int = 16,
    /**
     * Tunnels a session may open in all when its clients cannot send the secret, at least this many
     * and three per allowed host, so a local process that finds the port can open only a few.
     */
    val minSessionTunnels: Int = 48,
) {
    private companion object {
        const val RELAY_TUNNEL_BYTES = 16L * 1024 * 1024
    }
}
