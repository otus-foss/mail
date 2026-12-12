package com.otusfoss.mail.feature.mailsettings.presentation

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.otusfoss.mail.core.relay.domain.RelayHealthResult
import com.otusfoss.mail.core.relay.domain.RelayToken
import com.otusfoss.mail.core.relay.domain.RelayTokenStore
import com.otusfoss.mail.core.settings.domain.ImageRoute
import com.otusfoss.mail.core.settings.domain.RelayAddress
import com.otusfoss.mail.core.settings.domain.parseRelayUrl

/**
 * The own relay as it is typed, starting from the [saved] route's address. A saved token is never
 * put into the form: [token] holds only what the user types now, in memory, and the form has no
 * text form that could print it. Leaving the field empty keeps the saved token of the same relay,
 * unless [removeToken] was tapped.
 */
class OwnRelayForm internal constructor(
    saved: ImageRoute,
) {
    private val savedUrl = (saved as? ImageRoute.OwnRelay)?.url

    var address: String by mutableStateOf(savedUrl.orEmpty())
        private set

    var token: String by mutableStateOf("")
        private set

    /** Whether Done forgets the saved token. */
    var removesToken: Boolean by mutableStateOf(false)
        private set

    /** Whether Test connection is waiting for an answer. */
    var checking: Boolean by mutableStateOf(false)
        private set

    /** What Test connection found for the address as it is typed now; null before a test. */
    var result: RelayHealthResult? by mutableStateOf(null)
        private set

    /** Whether the last Done failed because the device refused to store or forget the token. */
    var tokenRefused: Boolean by mutableStateOf(false)
        private set

    /** How many times Done failed. The sheet, which Done slid away, comes back for each. */
    var failedSaves: Int by mutableIntStateOf(0)
        private set

    private var checkRun = 0

    /** The relay the address names, or null while it names none. */
    val relay: RelayAddress? get() = parseRelayUrl(address)

    /** Done saves only an address that names a relay. */
    val canSave: Boolean get() = relay != null

    /** Whether Done keeps the token saved earlier: the address is still that relay's, and nothing replaces it. */
    val keepsSavedToken: Boolean
        get() = savedUrl != null && relay?.url == savedUrl && token.isBlank() && !removesToken

    fun editAddress(text: String) {
        address = text
        // An answer still on its way is for the address before.
        checkRun++
        checking = false
        result = null
    }

    fun editToken(text: String) {
        token = text
        tokenRefused = false
    }

    fun removeToken() {
        token = ""
        removesToken = true
    }

    /** Starts a test and returns its number, which [endCheck] takes. */
    internal fun startCheck(): Int {
        checking = true
        result = null
        return ++checkRun
    }

    /** Shows what test [run] found, unless the address changed or another test started since. */
    internal fun endCheck(
        run: Int,
        found: RelayHealthResult?,
    ) {
        if (run != checkRun) return
        checking = false
        result = found
    }

    internal fun refuse() {
        tokenRefused = true
        failedSaves++
    }

    /**
     * What Done does with the token for the relay at [url]: stores a typed one for that relay, keeps
     * the saved one of the same relay, and otherwise forgets it, so a token saved for one relay is
     * never left for another.
     */
    internal fun tokenChange(url: String): TokenChange =
        when {
            token.isNotBlank() -> TokenChange.Replace(RelayToken(token.trim(), url))
            keepsSavedToken -> TokenChange.Keep
            else -> TokenChange.Forget
        }
}

/** What saving an own relay does with its token. */
internal sealed interface TokenChange {
    data object Keep : TokenChange

    data object Forget : TokenChange

    class Replace(
        val token: RelayToken,
    ) : TokenChange
}

/** Makes this change in [tokens]; false when the device refused, and the token is as it was or gone. */
internal fun TokenChange.applyTo(tokens: RelayTokenStore): Boolean =
    when (this) {
        TokenChange.Keep -> true
        TokenChange.Forget -> tokens.clear()
        is TokenChange.Replace -> tokens.write(token)
    }
