package com.otusfoss.mail.feature.mailsettings.presentation

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.otusfoss.mail.core.messages.domain.RemoteImages
import com.otusfoss.mail.core.relay.domain.RelayHealth
import com.otusfoss.mail.core.relay.domain.RelayHealthResult
import com.otusfoss.mail.core.relay.domain.RelayTokenStore
import com.otusfoss.mail.core.relay.domain.forgetUnlessUsedBy
import com.otusfoss.mail.core.settings.domain.ImageRoute
import com.otusfoss.mail.core.settings.domain.usesRelay
import com.otusfoss.mail.core.settings.presentation.MailBehaviorState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.coroutines.CoroutineContext

/**
 * Settings › Privacy & security › Load images through. The route is saved with [behavior]. The own
 * relay's token goes only to [tokens], always on [io], since the platform's key store may block; it
 * is forgotten as soon as another route is picked, and at the start if no route uses it. [health]
 * answers Test connection, in [scope].
 */
class ImageRouteState(
    private val behavior: MailBehaviorState,
    private val tokens: RelayTokenStore,
    private val health: RelayHealth,
    private val scope: CoroutineScope,
    private val io: CoroutineContext = Dispatchers.IO,
) {
    val route: ImageRoute get() = behavior.behavior.read.imageRoute

    /** Load images: for which senders they load at all. */
    val rule: RemoteImages get() = behavior.behavior.read.remoteImages

    /** The own relay being typed, while its sheet is open. */
    var form: OwnRelayForm? by mutableStateOf(null)
        private set

    /** Whether to offer Load images › Always: a relay was just picked in place of the direct route. */
    var suggestsAlways: Boolean by mutableStateOf(false)
        private set

    /** Whether a token is saved for the relay in use. It only decides what the form shows, never what Done does. */
    var hasToken: Boolean by mutableStateOf(false)
        private set

    /** Whether Done's save is under way; a second tap waits for it. */
    var saving: Boolean by mutableStateOf(false)
        private set

    /** What of the open sheets a recreated screen brings back. */
    val draft: RouteDraft get() = RouteDraft(form != null, form?.address.orEmpty(), suggestsAlways)

    init {
        val used = route
        scope.launch { hasToken = withContext(io) { tokens.forgetUnlessUsedBy(used) && tokens.holdsTokenOf(used) } }
    }

    /** Picks [choice]. The direct route and the Otus relay apply at once; an own relay opens its [form]. */
    fun choose(choice: ImageRouteChoice) {
        when (choice) {
            ImageRouteChoice.Direct -> use(ImageRoute.Direct)
            ImageRouteChoice.OtusRelay -> use(ImageRoute.OtusRelay)
            ImageRouteChoice.OwnRelay -> form = OwnRelayForm(route)
        }
    }

    /** Saves a route that needs no token, and forgets the one an own relay had. */
    private fun use(next: ImageRoute) {
        if (next == route) return
        val offers = offersAlwaysFor(next)
        behavior.updateRead { it.copy(imageRoute = next) }
        hasToken = false
        scope.launch { withContext(io) { tokens.clear() } }
        suggestsAlways = offers
    }

    /** Asks the typed address whether a relay runs there. The answer is dropped once the address changes. */
    fun testConnection() {
        val form = this.form
        val relay = form?.relay
        if (relay == null || form.checking) return
        val run = form.startCheck()
        scope.launch {
            var result: RelayHealthResult? = null
            try {
                result = health.check(relay.url)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                result = RelayHealthResult.Unreachable
            } finally {
                form.endCheck(run, result)
            }
        }
    }

    /**
     * Saves the typed relay with what the form says of its token, then closes the form. The token is
     * stored, or forgotten, before the route changes. When the device refuses either, the route
     * stays as it was, so a relay is never used with a token meant for another or without the one
     * the user gave it; the form stays open with its address and says so.
     */
    fun saveForm() {
        val form = this.form
        val relay = form?.relay
        if (relay == null || saving) return
        val change = form.tokenChange(relay.url)
        saving = true
        scope.launch {
            try {
                if (withContext(io) { change.applyTo(tokens) }) saved(relay.url, change) else form.refuse()
            } finally {
                saving = false
            }
        }
    }

    private fun saved(
        url: String,
        change: TokenChange,
    ) {
        val offers = offersAlwaysFor(ImageRoute.OwnRelay(url))
        behavior.updateRead { it.copy(imageRoute = ImageRoute.OwnRelay(url)) }
        hasToken = change is TokenChange.Replace || (change == TokenChange.Keep && hasToken)
        form = null
        suggestsAlways = offers
    }

    /** Closes the form and keeps the saved route. */
    fun closeForm() {
        form = null
    }

    /** Closes everything the row opened: the form, with what was typed, and the offer. */
    fun dismiss() {
        form = null
        suggestsAlways = false
    }

    /** Answers the offer: [accepted] loads images for every sender; either way the offer closes. */
    fun answerAlways(accepted: Boolean) {
        if (accepted) behavior.updateRead { it.copy(remoteImages = RemoteImages.Always) }
        suggestsAlways = false
    }

    /** Brings back what [draft] kept of the sheets after the screen was recreated. Never a token. */
    fun restore(draft: RouteDraft) {
        if (draft.formOpen && form == null) form = OwnRelayForm(route).apply { editAddress(draft.address) }
        if (draft.offersAlways) suggestsAlways = true
    }

    /** The offer follows only a move from the direct route to a relay, while images load for fewer than everyone. */
    private fun offersAlwaysFor(next: ImageRoute): Boolean =
        route == ImageRoute.Direct && next.usesRelay && rule != RemoteImages.Always
}

private fun RelayTokenStore.holdsTokenOf(route: ImageRoute): Boolean =
    route is ImageRoute.OwnRelay && read(route.url) != null
