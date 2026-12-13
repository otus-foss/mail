package com.otusfoss.mail.core.relay.domain

import com.otusfoss.mail.core.settings.domain.ImageRoute
import com.otusfoss.mail.core.settings.domain.OTUS_RELAY_URL
import com.otusfoss.mail.core.settings.domain.RelayAddress
import com.otusfoss.mail.core.settings.domain.parseRelayUrl

/**
 * The relay this route sends images through, or null for the direct route and for an own relay
 * whose saved address names no relay; such a route loads nothing until the user gives it an
 * address. The Otus relay takes Privacy Pass tokens. The user's own relay takes its static [token],
 * but only one saved for exactly this relay's origin: a token of another relay is dropped, so it
 * is never sent to a relay it was not given to.
 */
fun ImageRoute.relayEndpoint(token: RelayToken?): RelayEndpoint? =
    when (this) {
        ImageRoute.Direct -> null
        ImageRoute.OtusRelay -> parseRelayUrl(OTUS_RELAY_URL)?.endpoint(RelayAuth.PrivacyPass)
        is ImageRoute.OwnRelay -> parseRelayUrl(url)?.let { it.endpoint(ownAuth(token, it)) }
    }

/** [relayEndpoint] with the token [tokens] keeps for this route's relay. It reads the store: not on the main thread. */
fun ImageRoute.relayEndpoint(tokens: RelayTokenStore): RelayEndpoint? =
    relayEndpoint((this as? ImageRoute.OwnRelay)?.let { parseRelayUrl(it.url) }?.let { tokens.read(it.url) })

private fun ownAuth(
    token: RelayToken?,
    relay: RelayAddress,
): RelayAuth = token?.takeIf { it.origin == relay.url }?.let { RelayAuth.Static(it.value) } ?: RelayAuth.None

private fun RelayAddress.endpoint(auth: RelayAuth) = RelayEndpoint(host, port, auth)
