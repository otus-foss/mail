package com.otusfoss.mail.feature.mailsettings.presentation.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.otusfoss.core.designsystem.resources.Res
import com.otusfoss.core.designsystem.resources.symbol_delete
import com.otusfoss.core.designsystem.shared.controls.elements.PlainButton
import com.otusfoss.core.designsystem.shared.controls.elements.UiAction
import com.otusfoss.core.designsystem.shared.input.elements.InputField
import com.otusfoss.core.designsystem.shared.input.elements.InputKind
import com.otusfoss.core.designsystem.shared.input.elements.InputNote
import com.otusfoss.core.designsystem.shared.overlays.components.SheetFrame
import com.otusfoss.core.designsystem.shared.overlays.elements.sheetFieldInset
import com.otusfoss.core.designsystem.shared.rows.components.Collapsible
import com.otusfoss.core.designsystem.shared.rows.components.SheetRow
import com.otusfoss.core.designsystem.theme.tokens.overlays.SheetTokens
import com.otusfoss.mail.feature.mailsettings.presentation.ImageRouteState
import com.otusfoss.mail.feature.mailsettings.presentation.OwnRelayForm

/**
 * The user's own relay: its address, the token it asks for if any, and Test connection, which says
 * what it found under them. Done saves both and stays off while the address names no relay, so images
 * are never sent to a half-typed address. Going back, the scrim, or a swipe down discards what was
 * typed. A saved token is never shown or put into the field: the field says one is saved, typing
 * replaces it, and Remove forgets it.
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
        Column(Modifier.verticalScroll(rememberScrollState()).padding(bottom = SheetTokens.inset)) {
            InputField(
                "Relay address",
                form.address,
                form::editAddress,
                Modifier.sheetFieldInset(),
                placeholder = "relay.example.com",
                note = InputNote(ADDRESS_HINT).takeIf { form.address.isNotBlank() && form.relay == null },
                kind = InputKind.Url,
            )
            InputField(
                "Access token",
                form.token,
                form::editToken,
                Modifier.sheetFieldInset(),
                placeholder = if (savedToken) "Saved. Type to replace." else "Optional",
                note = form.tokenNote(state.hasToken),
                kind = InputKind.Password,
            )
            RelayAnswer(form.result)
            Collapsible(savedToken) { SheetRow(Res.drawable.symbol_delete, "Remove saved token", form::removeToken) }
            PlainButton(
                if (form.checking) "Testing…" else "Test connection",
                state::testConnection,
                enabled = form.canSave && !form.checking,
            )
        }
    }
}

private const val ADDRESS_HINT =
    "Use a host name or an https:// address, with a port if it needs one and nothing after it."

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
