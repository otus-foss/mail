package com.otusfoss.mail.core.relay.domain

import com.otusfoss.mail.core.settings.domain.ImageRoute
import com.otusfoss.mail.core.settings.domain.OTUS_RELAY_URL
import com.otusfoss.mail.core.settings.domain.RelayAddress
import com.otusfoss.mail.core.settings.domain.parseRelayUrl

/**
 * The relay this route sends images through, or null for the direct route and for an own relay
 * whose saved address is not one. The Otus relay takes Privacy Pass tokens; the user's own relay
 * takes its static [token], or nothing when none is saved.
 */
fun ImageRoute.relayEndpoint(token: RelayToken?): RelayEndpoint? =
    when (this) {
        ImageRoute.Direct -> {
            null
        }

        ImageRoute.OtusRelay -> {
            parseRelayUrl(OTUS_RELAY_URL)?.endpoint(RelayAuth.PrivacyPass)
        }

        is ImageRoute.OwnRelay -> {
            parseRelayUrl(url)?.endpoint(token?.let { RelayAuth.Static(it.value) } ?: RelayAuth.None)
        }
    }

private fun RelayAddress.endpoint(auth: RelayAuth) = RelayEndpoint(host, port, auth)
