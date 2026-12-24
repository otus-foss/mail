package com.otusfoss.mail.feature.compose.presentation.screens

import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import com.otusfoss.core.designsystem.resources.Res
import com.otusfoss.core.designsystem.resources.symbol_reply
import com.otusfoss.core.designsystem.shared.pages.components.Subpage
import com.otusfoss.core.designsystem.shared.settings.components.SettingPageRow
import com.otusfoss.core.designsystem.shared.settings.components.SettingToggleRow
import com.otusfoss.core.designsystem.shared.settings.components.SettingsSection
import com.otusfoss.mail.core.messages.domain.SendIdentity
import com.otusfoss.mail.core.messages.domain.signature
import com.otusfoss.mail.core.text.accountLabel
import com.otusfoss.mail.feature.compose.presentation.SignaturesState
import com.otusfoss.mail.feature.compose.presentation.components.SignatureNotice

/**
 * Settings › Mail behavior › Signatures: whether replies get a signature, then every address by
 * account with the start of its signature. Tapping one runs [onEdit].
 */
@Composable
fun SignaturesScreen(
    state: SignaturesState,
    inReplies: Boolean,
    onInRepliesChange: (Boolean) -> Unit,
    onBack: () -> Unit,
    onEdit: (SendIdentity) -> Unit,
) {
    LaunchedEffect(state) { state.load() }
    Subpage("Signatures", onBack) {
        // Rows sit against each other, without the page's gap between its parts.
        Column {
            SettingToggleRow("Add to replies", inReplies, onInRepliesChange, icon = Res.drawable.symbol_reply)
            SignatureNotice(state)
            state.accountList.forEach { account ->
                val identities = state.identities.filter { it.accountId == account.id }
                if (identities.isNotEmpty()) {
                    SettingsSection(accountLabel(listOf(account.name), state.accountList.size)) {
                        identities.forEach { identity -> SignatureRow(identity) { onEdit(identity) } }
                    }
                }
            }
        }
    }
}

@Composable
private fun SignatureRow(
    identity: SendIdentity,
    onClick: () -> Unit,
) {
    SettingPageRow(
        identity.sender.address,
        onClick,
        description = identity.signature.preview.ifEmpty { "No signature" },
        fadesDescription = true,
    )
}
