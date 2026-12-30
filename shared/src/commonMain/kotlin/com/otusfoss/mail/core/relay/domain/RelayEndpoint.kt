package com.otusfoss.mail.core.relay.domain

/** A relay the app opens tunnels through: TLS to [host] on [port], with [auth] on each CONNECT. */
data class RelayEndpoint(
    val host: String,
    val port: Int = 443,
    val auth: RelayAuth,
)

/** How a relay checks each CONNECT. */
sealed interface RelayAuth {
    /** Anonymous Privacy Pass tokens (RFC 9578, type 0x0002) the relay issues; one per tunnel. */
    data object PrivacyPass : RelayAuth

    /** A fixed secret the relay's operator handed out, sent as `Bearer`. */
    class Static(
        val token: String,
    ) : RelayAuth {
        override fun toString(): String = "Static(<hidden>)"
    }

    /** No authentication, for a relay that allows it. */
    data object None : RelayAuth
}

/**
 * Supplies the `Proxy-Authorization` value for each tunnel to a relay. A Privacy Pass value is
 * spent by the CONNECT that carries it and is never handed out twice.
 */
interface RelayCredentials {
    /** Fetches missing credentials before the relay starts its request timer. Does not spend a token. */
    suspend fun prepare(endpoint: RelayEndpoint) = Unit

    /** The header value for the next CONNECT, or null when none is available, such as an empty token pool. */
    suspend fun next(endpoint: RelayEndpoint): String?

    /** The relay answered 407 to [value]: drop it, and the key it names when that key is gone. */
    suspend fun rejected(
        endpoint: RelayEndpoint,
        value: String,
    )
}

/** Why a tunnel through the relay did not open. */
enum class TunnelFailure {
    /** TLS to the relay failed, or it closed or timed out before answering. */
    Unreachable,

    /** 407 twice, or no credential was available. */
    Unauthorized,

    /** 403: the relay refused the destination. */
    Forbidden,

    /** 429 or 503: the relay is limiting this client or shedding load. */
    Busy,

    /** 502 or 504: the relay could not reach the image host. */
    Upstream,
}
