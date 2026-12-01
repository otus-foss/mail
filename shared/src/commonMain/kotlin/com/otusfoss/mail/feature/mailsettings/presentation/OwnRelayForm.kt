package com.otusfoss.mail.feature.mailsettings.presentation

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.otusfoss.mail.core.relay.domain.RelayHealthResult
import com.otusfoss.mail.core.settings.domain.RelayAddress
import com.otusfoss.mail.core.settings.domain.parseRelayUrl

/**
 * The own relay as it is typed: its [address], its optional [token], and what Test connection
 * found. It is held in memory only while its sheet is open and is never saved with the screen,
 * and it has no text form that could print the token. [ImageRouteState] changes it.
 */
class OwnRelayForm internal constructor(
    address: String = "",
    token: String = "",
) {
    var address: String by mutableStateOf(address)
        internal set

    var token: String by mutableStateOf(token)
        internal set

    /** Whether Test connection is waiting for an answer. */
    var checking: Boolean by mutableStateOf(false)
        internal set

    /** What Test connection found for the address as it is typed now; null before a test. */
    var result: RelayHealthResult? by mutableStateOf(null)
        internal set

    /** The relay the address names, or null while it is not an `https://` origin. */
    val relay: RelayAddress? get() = parseRelayUrl(address)

    /** Done saves only an address that names a relay. */
    val canSave: Boolean get() = relay != null
}
