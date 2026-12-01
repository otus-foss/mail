package com.otusfoss.mail.feature.mailsettings.presentation.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.otusfoss.core.designsystem.shared.controls.elements.ActionButton
import com.otusfoss.core.designsystem.shared.controls.elements.UiAction
import com.otusfoss.core.designsystem.shared.input.elements.InputField
import com.otusfoss.core.designsystem.shared.input.elements.InputKind
import com.otusfoss.core.designsystem.shared.input.elements.InputNote
import com.otusfoss.core.designsystem.shared.overlays.components.SheetFrame
import com.otusfoss.core.designsystem.shared.overlays.elements.sheetBodyInset
import com.otusfoss.core.designsystem.theme.tokens.layout.PageTokens
import com.otusfoss.mail.core.relay.domain.RelayHealthResult
import com.otusfoss.mail.feature.mailsettings.presentation.ImageRouteState
import com.otusfoss.mail.feature.mailsettings.presentation.OwnRelayForm

/**
 * The user's own relay: its address, the token it asks for if any, and Test connection. Done saves
 * both and stays off while the address names no relay, so images are never sent to a half-typed
 * address. The scrim, Back, or a swipe down discards what was typed. A saved token is never shown
 * or put into the field: the field says one is saved, typing replaces it, and Remove forgets it.
 */
@Composable
internal fun OwnRelaySheet(
    form: OwnRelayForm,
    state: ImageRouteState,
) {
    val savedToken = state.hasToken && form.keepsSavedToken
    SheetFrame(
        "My own relay",
        onDismiss = state::closeForm,
        done = UiAction("Done", enabled = form.canSave && !state.saving, onClick = state::saveForm),
    ) {
        Column(
            Modifier.verticalScroll(rememberScrollState()).sheetBodyInset(),
            verticalArrangement = Arrangement.spacedBy(PageTokens.rowGap),
        ) {
            InputField(
                "Relay address",
                form.address,
                form::editAddress,
                placeholder = "relay.example.com",
                note = form.addressNote,
                kind = InputKind.Url,
            )
            InputField(
                "Access token",
                form.token,
                form::editToken,
                placeholder = if (savedToken) "Saved. Type to replace." else "Optional",
                note = form.tokenNote(state.hasToken),
                kind = InputKind.Password,
            )
            if (savedToken) ActionButton("Remove saved token", form::removeToken, Modifier.fillMaxWidth())
            ActionButton(
                if (form.checking) "Testing…" else "Test connection",
                state::testConnection,
                Modifier.fillMaxWidth(),
                enabled = form.canSave && !form.checking,
            )
        }
    }
}

/** The line under the address: what is wrong with it, what Test connection found, or what it is for. */
internal val OwnRelayForm.addressNote: InputNote
    get() =
        when {
            address.isNotBlank() && relay == null -> InputNote(ADDRESS_HINT)
            result == RelayHealthResult.Reachable -> InputNote("A relay answered at this address.", valid = true)
            result == RelayHealthResult.NotARelay -> InputNote(NOT_A_RELAY, valid = false)
            result == RelayHealthResult.Unreachable -> InputNote("No relay answered at this address.", valid = false)
            else -> InputNote(ADDRESS_PURPOSE)
        }

private const val ADDRESS_HINT =
    "Use a host name or an https:// address, with a port if it needs one and nothing after it."
private const val ADDRESS_PURPOSE = "The HTTPS address of a relay you run. Test connection asks it whether it is up."
private const val NOT_A_RELAY = "A server answered, but not as a relay does."

/**
 * The line under the token: that the device refused it, what Done does with the [saved] one, or
 * what the field is for. A failure is marked not valid, so screen readers announce it.
 */
internal fun OwnRelayForm.tokenNote(saved: Boolean): InputNote =
    when {
        tokenRefused -> InputNote(TOKEN_REFUSED, valid = false)
        saved && removesToken -> InputNote("Done removes the saved token.")
        saved && token.isBlank() && !keepsSavedToken -> InputNote(TOKEN_OF_ANOTHER)
        else -> InputNote("Only if your relay asks for one. Kept in this device's protected storage.")
    }

private const val TOKEN_REFUSED = "This device could not store the token safely, so nothing was saved."
private const val TOKEN_OF_ANOTHER = "Done removes the saved token, which belongs to another address."
