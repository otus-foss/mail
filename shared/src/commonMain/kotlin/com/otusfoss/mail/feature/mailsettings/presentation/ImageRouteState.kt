package com.otusfoss.mail.feature.mailsettings.presentation

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.otusfoss.mail.core.messages.domain.RemoteImages
import com.otusfoss.mail.core.relay.domain.RelayHealth
import com.otusfoss.mail.core.relay.domain.RelayToken
import com.otusfoss.mail.core.relay.domain.RelayTokenStore
import com.otusfoss.mail.core.settings.domain.ImageRoute
import com.otusfoss.mail.core.settings.domain.usesRelay
import com.otusfoss.mail.core.settings.presentation.MailBehaviorState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/** What Load images through offers. An own relay's address is typed after it is picked. */
enum class ImageRouteChoice { Direct, OtusRelay, OwnRelay }

val ImageRoute.choice: ImageRouteChoice
    get() =
        when (this) {
            ImageRoute.Direct -> ImageRouteChoice.Direct
            ImageRoute.OtusRelay -> ImageRouteChoice.OtusRelay
            is ImageRoute.OwnRelay -> ImageRouteChoice.OwnRelay
        }

/**
 * Settings › Privacy & security › Load images through. The route is saved with [behavior]; the own
 * relay's token goes only to [tokens] and is forgotten as soon as another route is picked. [health]
 * answers Test connection, in [scope].
 */
class ImageRouteState(
    private val behavior: MailBehaviorState,
    private val tokens: RelayTokenStore,
    private val health: RelayHealth,
    private val scope: CoroutineScope,
) {
    val route: ImageRoute get() = behavior.behavior.read.imageRoute

    /** The own relay being typed, while its sheet is open. */
    var form: OwnRelayForm? by mutableStateOf(null)
        private set

    /**
     * Whether to offer Load images › Always: a relay was just picked while images load only for
     * some senders, or for none.
     */
    var suggestsAlways: Boolean by mutableStateOf(false)
        private set

    /** Whether the last own relay was not saved because the device refused to keep its token. */
    var tokenRefused: Boolean by mutableStateOf(false)
        private set

    private var check: Job? = null

    /** Picks [choice]. The direct route and the Otus relay apply at once; an own relay opens its [form]. */
    fun choose(choice: ImageRouteChoice) {
        tokenRefused = false
        when (choice) {
            ImageRouteChoice.Direct -> use(ImageRoute.Direct)
            ImageRouteChoice.OtusRelay -> use(ImageRoute.OtusRelay)
            ImageRouteChoice.OwnRelay -> form = ownRelayForm(route, tokens)
        }
    }

    /** Saves a [route] that needs no token, and forgets the one an own relay had. */
    private fun use(route: ImageRoute) {
        if (route == this.route) return
        behavior.updateRead { it.copy(imageRoute = route) }
        tokens.clear()
        suggestsAlways = route.usesRelay && !loadsAlways
    }

    fun editAddress(text: String) {
        val form = form ?: return
        check?.cancel()
        form.address = text
        form.checking = false
        form.result = null
    }

    fun editToken(text: String) {
        form?.token = text
    }

    /** Asks the typed address whether a relay runs there; the answer is dropped once the address changes. */
    fun testConnection() {
        val form = form ?: return
        val relay = form.relay ?: return
        check?.cancel()
        form.checking = true
        form.result = null
        check =
            scope.launch {
                val result = health.check(relay.url)
                form.result = result
                form.checking = false
            }
    }

    /** Closes the form and keeps the saved route. */
    fun closeForm() {
        check?.cancel()
        form = null
    }

    /**
     * Saves the typed relay and its token, then closes the form. A blank token forgets the saved
     * one. When the device refuses to keep the token, the route stays as it was, so the relay is
     * never used without the token the user gave it, and [tokenRefused] says so.
     */
    fun saveForm() {
        val form = form
        val relay = form?.relay ?: return
        closeForm()
        tokenRefused = !tokens.keep(form.token.trim(), relay.url)
        if (tokenRefused) return
        val changesKind = route !is ImageRoute.OwnRelay
        behavior.updateRead { it.copy(imageRoute = ImageRoute.OwnRelay(relay.url)) }
        suggestsAlways = changesKind && !loadsAlways
    }

    /** Loads images for every sender, as the offer after picking a relay suggests. */
    fun acceptAlways() {
        behavior.updateRead { it.copy(remoteImages = RemoteImages.Always) }
        suggestsAlways = false
    }

    fun declineAlways() {
        suggestsAlways = false
    }

    private val loadsAlways: Boolean get() = behavior.behavior.read.remoteImages == RemoteImages.Always
}

/** The saved own relay with its token, or an empty form while [route] is another one. */
private fun ownRelayForm(
    route: ImageRoute,
    tokens: RelayTokenStore,
): OwnRelayForm =
    if (route is ImageRoute.OwnRelay) {
        OwnRelayForm(
            route.url,
            tokens.read(route.url)?.value.orEmpty(),
        )
    } else {
        OwnRelayForm()
    }

/** Keeps [token], or forgets the saved one for a blank token; false when the device refused. */
private fun RelayTokenStore.keep(
    token: String,
    origin: String,
): Boolean = if (token.isNotEmpty()) write(RelayToken(token, origin)) else clear()
