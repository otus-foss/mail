package com.otusfoss.mail.feature.mailsettings.presentation.components

import androidx.compose.runtime.Composable
import com.otusfoss.core.designsystem.resources.Res
import com.otusfoss.core.designsystem.resources.symbol_shield
import com.otusfoss.core.designsystem.shared.overlays.components.ConfirmDialog
import com.otusfoss.core.designsystem.shared.selection.components.ChoiceOptions
import com.otusfoss.core.designsystem.shared.selection.components.ChoiceRow
import com.otusfoss.core.designsystem.shared.selection.components.ChoiceSheet
import com.otusfoss.core.settings.presentation.components.ChoiceRowSpec
import com.otusfoss.mail.core.settings.domain.ImageRoute
import com.otusfoss.mail.core.settings.domain.parseRelayUrl
import com.otusfoss.mail.feature.mailsettings.presentation.ImageRouteChoice
import com.otusfoss.mail.feature.mailsettings.presentation.ImageRouteState
import com.otusfoss.mail.feature.mailsettings.presentation.choice

/**
 * The Load images through row: how the images that Load images allows travel. It names the route,
 * or the user's own relay by its host, and opens [ImageRouteSheets].
 */
internal fun imageRouteRow(state: ImageRouteState): ChoiceRowSpec =
    ChoiceRowSpec(
        IMAGE_ROUTE_TITLE,
        state.route.summary,
        { ImageRouteSheets(state, it) },
        ImageRouteChoice.entries.map { it.title },
        Res.drawable.symbol_shield,
        keywords = listOf("Relay", "Proxy", "Tracking", "IP address"),
    )

/**
 * Picks the route. Directly and Otus relay apply at once, like every choice sheet; My own relay
 * opens [OwnRelaySheet] over this one, and only its Done saves. After a relay is picked while
 * images do not load for every sender, a dialog offers Load images › Always.
 */
@Composable
private fun ImageRouteSheets(
    state: ImageRouteState,
    onDismiss: () -> Unit,
) {
    ChoiceSheet(
        IMAGE_ROUTE_TITLE,
        ChoiceOptions(ImageRouteChoice.entries, state.route.choice, ImageRouteChoice.Direct),
        row = { ChoiceRow(it.title, it.description) },
        onSelect = state::choose,
        onDismiss = {
            state.declineAlways()
            onDismiss()
        },
        footnote = if (state.tokenRefused) TOKEN_REFUSED else RELAY_FOOTNOTE,
    )
    state.form?.let { OwnRelaySheet(it, state) }
    if (state.suggestsAlways) {
        ConfirmDialog(
            "Load images for every sender?",
            "Through a relay, senders see the relay's address instead of yours, and images download when " +
                "mail arrives, not when you read it. Loading them for every sender no longer tells senders " +
                "where you are or when you read. A sender may still count the download as an open.",
            "Switch to Always",
            onConfirm = state::acceptAlways,
            onDismiss = state::declineAlways,
            dismissLabel = "Not now",
        )
    }
}

private const val IMAGE_ROUTE_TITLE = "Load images through"

private const val RELAY_FOOTNOTE =
    "A relay only carries images of mail that arrives after you choose it. A phone that is asleep or " +
        "offline may not have them ready when you open the mail."

private const val TOKEN_REFUSED =
    "This device could not store the token safely, so your relay was not saved. Try again."

/** The route as its row names it: an own relay by its host. */
internal val ImageRoute.summary: String
    get() =
        when (this) {
            is ImageRoute.OwnRelay -> parseRelayUrl(url)?.host ?: choice.title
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
            ImageRouteChoice.Direct -> "Senders can see your IP address and when you open their mail"
            ImageRouteChoice.OtusRelay -> RELAY_DESCRIPTION
            ImageRouteChoice.OwnRelay -> "The same, through a relay you run"
        }

private const val RELAY_DESCRIPTION =
    "Downloads images when mail arrives. Senders see the relay, not you, and may count an open you never " +
        "made. The relay sees which image hosts you contact, never the images"

/** What every relay route does, for the section's info button. */
internal val RelayInfo: List<String> =
    listOf(
        "Load images through decides how the images that Load images allows travel. Directly, the message " +
            "loads them from the sender's servers when you open it, so senders can see your IP address and " +
            "when you open their mail.",
        "Through a relay, Mail downloads the images in the background when mail arrives and shows them " +
            "from this device. Senders see the relay's address, not yours. A sender may count the download " +
            "as an open even if you never read the message. The relay sees which image hosts you contact, " +
            "your IP address, and how much data passes, but never the images or their addresses.",
        "Images download in the background, so a phone that is asleep, offline, or saving data may not " +
            "have them ready. Mail then shows a placeholder and never loads them directly instead.",
    )
