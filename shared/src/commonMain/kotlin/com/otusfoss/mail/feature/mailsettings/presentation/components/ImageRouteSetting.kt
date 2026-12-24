package com.otusfoss.mail.feature.mailsettings.presentation.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import com.otusfoss.core.designsystem.resources.Res
import com.otusfoss.core.designsystem.resources.symbol_swap_horiz
import com.otusfoss.core.designsystem.shared.overlays.components.ConfirmDialog
import com.otusfoss.core.designsystem.shared.selection.components.ChoiceOptions
import com.otusfoss.core.designsystem.shared.selection.components.ChoiceRow
import com.otusfoss.core.designsystem.shared.selection.components.ChoiceSheet
import com.otusfoss.core.settings.presentation.components.ChoiceRowSpec
import com.otusfoss.mail.core.settings.domain.ImageRoute
import com.otusfoss.mail.core.settings.domain.parseRelayUrl
import com.otusfoss.mail.feature.mailsettings.presentation.ImageRouteChoice
import com.otusfoss.mail.feature.mailsettings.presentation.ImageRouteState
import com.otusfoss.mail.feature.mailsettings.presentation.RouteDraft
import com.otusfoss.mail.feature.mailsettings.presentation.RouteDraftSaver
import com.otusfoss.mail.feature.mailsettings.presentation.choice

/**
 * The Load images through row: how the images that Load images allows travel. It names the route,
 * or the user's own relay by its host, and opens [ImageRouteSheets]. An own relay whose saved
 * address names no relay loads nothing, which the row says in place of a host.
 */
internal fun imageRouteRow(state: ImageRouteState): ChoiceRowSpec =
    ChoiceRowSpec(
        IMAGE_ROUTE_TITLE,
        state.route.summary,
        { ImageRouteSheets(state, it) },
        ImageRouteChoice.entries.map { it.title },
        Res.drawable.symbol_swap_horiz,
        description = "No images load until your relay has an address.".takeIf { state.route.needsAddress },
        keywords = listOf("Relay", "Proxy", "Tracking", "IP address"),
    )

/**
 * Picks the route. Directly and Otus relay apply at once, like every choice sheet; My own relay
 * opens [OwnRelaySheet] as a page of this one, and only its Done saves. After a relay is picked in place of
 * the direct route while images do not load for every sender, a dialog offers Load images ›
 * Always. The open form, its address, and the offer come back after the screen is recreated.
 */
@Composable
private fun ImageRouteSheets(
    state: ImageRouteState,
    onDismiss: () -> Unit,
) {
    var saved by rememberSaveable(stateSaver = RouteDraftSaver) { mutableStateOf(RouteDraft()) }
    LaunchedEffect(state) {
        state.restore(saved)
        snapshotFlow { state.draft }.collect { saved = it }
    }
    ChoiceSheet(
        IMAGE_ROUTE_TITLE,
        ChoiceOptions(ImageRouteChoice.entries, state.route.choice, ImageRouteChoice.Direct),
        row = { ChoiceRow(it.title, it.description) },
        onSelect = state::choose,
        onDismiss = {
            state.dismiss()
            onDismiss()
        },
        footnote = RELAY_FOOTNOTE,
        // Done slides the form away before the save ends, so a failed save shows a new one.
        pages = { state.form?.let { form -> key(form.failedSaves) { OwnRelaySheet(form, state) } } },
    )
    if (state.suggestsAlways) AlwaysOffer(state)
}

@Composable
private fun AlwaysOffer(state: ImageRouteState) {
    ConfirmDialog(
        "Load images for every sender?",
        "Through a relay, senders see the relay's address instead of yours, and images download when " +
            "mail arrives, not when you read it. With Always, every sender whose mail is not in Spam can " +
            "still tell that your address receives mail, when it arrives. Loading images by hand in an " +
            "open message shows the sender when you did.",
        "Switch to Always",
        onConfirm = { state.answerAlways(accepted = true) },
        onDismiss = { state.answerAlways(accepted = false) },
        dismissLabel = "Not now",
    )
}

private const val IMAGE_ROUTE_TITLE = "Load images through"

private const val RELAY_FOOTNOTE =
    "A relay only carries images of mail that arrives after you choose it. A device that is asleep or " +
        "offline may not have them ready when you open the mail."

/** Whether the route is an own relay whose saved address names no relay, so nothing loads. */
private val ImageRoute.needsAddress: Boolean get() = this is ImageRoute.OwnRelay && parseRelayUrl(url) == null

/** The route as its row names it: an own relay by its host. */
internal val ImageRoute.summary: String
    get() =
        when (this) {
            is ImageRoute.OwnRelay -> parseRelayUrl(url)?.host ?: "Needs an address"
            else -> choice.title
        }

internal val ImageRouteChoice.title: String
    get() =
        when (this) {
            ImageRouteChoice.Direct -> "Directly"
            ImageRouteChoice.OtusRelay -> "Otus relay"
            ImageRouteChoice.OwnRelay -> "My own relay"
        }

internal val ImageRouteChoice.description: String
    get() =
        when (this) {
            ImageRouteChoice.Direct -> "Senders can see your IP address and when you open their mail."
            ImageRouteChoice.OtusRelay -> OTUS_RELAY_DESCRIPTION
            ImageRouteChoice.OwnRelay -> OWN_RELAY_DESCRIPTION
        }

private const val OTUS_RELAY_DESCRIPTION =
    "Images download when mail arrives. Senders see the relay's address, not yours, and may count an " +
        "open you never made. The relay sees your IP address, which image hosts you contact, and when, " +
        "never the images."

private const val OWN_RELAY_DESCRIPTION =
    "The same, through a relay you run. If only you use it, its address links your mail across senders, " +
        "and at home that address is your own."

/** What every relay route does, for the section's info button. */
internal val RelayInfo: List<String> =
    listOf(
        "Load images through decides how the images that Load images allows travel. Directly, the message " +
            "loads them from the sender's servers when you open it, so senders can see your IP address and " +
            "when you open their mail.",
        "Through a relay, Mail downloads the images in the background when mail arrives and shows them " +
            "from this device. Senders see the relay's address, not yours. A sender may count the download " +
            "as an open even if you never read the message, and learns that your address receives mail. " +
            "The relay sees your IP address, which image hosts you contact, when, and how much data " +
            "passes, but never the images or their addresses.",
        "A relay that only you use gives every sender the same address, so senders who compare notes can " +
            "tell their mail goes to one person. Hosted at home, that address is your own.",
        "Images download in the background, so a device that is asleep, offline, or saving data may not " +
            "have them ready. Mail then shows a placeholder and never loads them directly instead.",
    )
