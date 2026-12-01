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
 * both and stays off while the address is not an `https://` one, so images are never sent to a
 * half-typed address. The scrim, Back, or a swipe down discards what was typed.
 */
@Composable
internal fun OwnRelaySheet(
    form: OwnRelayForm,
    state: ImageRouteState,
) {
    SheetFrame(
        "My own relay",
        onDismiss = state::closeForm,
        done = UiAction("Done", enabled = form.canSave, onClick = state::saveForm),
    ) {
        Column(
            Modifier.verticalScroll(rememberScrollState()).sheetBodyInset(),
            verticalArrangement = Arrangement.spacedBy(PageTokens.rowGap),
        ) {
            InputField(
                "Relay address",
                form.address,
                state::editAddress,
                placeholder = "relay.example.com",
                note = form.addressNote,
                kind = InputKind.Url,
            )
            InputField(
                "Access token",
                form.token,
                state::editToken,
                placeholder = "Optional",
                note = InputNote("Only if your relay asks for one. Kept in this device's protected storage."),
                kind = InputKind.Password,
            )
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
            address.isNotBlank() && relay == null -> {
                InputNote("Use an https:// address without a path.")
            }

            result == RelayHealthResult.Reachable -> {
                InputNote("A relay answered at this address.", valid = true)
            }

            result == RelayHealthResult.NotARelay -> {
                InputNote(
                    "A server answered, but not as a relay does.",
                    valid = false,
                )
            }

            result == RelayHealthResult.Unreachable -> {
                InputNote("Nothing answered at this address.", valid = false)
            }

            else -> {
                InputNote("The HTTPS address of a relay you run. Test connection asks it whether it is up.")
            }
        }
