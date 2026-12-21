package com.otusfoss.mail.core.relay.domain

/** What a relay's address answered when asked whether a relay runs there. */
enum class RelayHealthResult {
    /** A relay answered and accepts tunnels. */
    Reachable,

    /** Something answered at the address, but not as a relay does. */
    NotARelay,

    /** Nothing answered in time, or the address is not one a relay can have. */
    Unreachable,
}

/**
 * Asks the relay at [url], an `https://` origin, whether it is up. It is the only request Settings
 * sends a relay, and only on a tap on Test connection; it carries no token.
 */
fun interface RelayHealth {
    suspend fun check(url: String): RelayHealthResult
}
