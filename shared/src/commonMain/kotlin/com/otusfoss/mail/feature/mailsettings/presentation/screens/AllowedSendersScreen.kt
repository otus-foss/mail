package com.otusfoss.mail.feature.mailsettings.presentation.screens

import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import com.otusfoss.core.designsystem.resources.Res
import com.otusfoss.core.designsystem.resources.symbol_close
import com.otusfoss.core.designsystem.shared.controls.elements.IconButton
import com.otusfoss.core.designsystem.shared.controls.elements.IconButtonLook
import com.otusfoss.core.designsystem.shared.controls.elements.Symbol
import com.otusfoss.core.designsystem.shared.pages.components.Subpage
import com.otusfoss.core.designsystem.shared.pages.elements.EmptyNote
import com.otusfoss.core.designsystem.shared.rows.elements.RowCaption
import com.otusfoss.core.designsystem.shared.settings.components.SettingRow
import com.otusfoss.mail.core.settings.domain.withoutSender
import com.otusfoss.mail.core.settings.presentation.MailBehaviorState

/**
 * Settings › Privacy & security › Allowed senders: everyone whose remote images always load, added
 * with Always after showing a mail's images. The ✕ makes a sender ask first again.
 */
@Composable
fun AllowedSendersScreen(
    state: MailBehaviorState,
    onBack: () -> Unit,
) {
    val senders = state.behavior.read.allowedSenders
    Subpage("Allowed senders", onBack) {
        if (senders.isEmpty()) {
            EmptyNote("No allowed senders yet. Open a mail's More actions, then choose Always show images.")
        } else {
            Column {
                RowCaption("Images always load from")
                senders.forEach { address ->
                    SettingRow(address, onClick = null) {
                        IconButton(
                            "Remove $address",
                            { state.updateRead { it.withoutSender(address) } },
                            look = IconButtonLook.Bare,
                        ) { Symbol(Res.drawable.symbol_close) }
                    }
                }
            }
        }
    }
}
