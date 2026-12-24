package com.otusfoss.mail.feature.compose.presentation.screens

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import com.otusfoss.core.designsystem.resources.Res
import com.otusfoss.core.designsystem.resources.symbol_reply
import com.otusfoss.core.designsystem.shared.pages.components.PageNote
import com.otusfoss.core.designsystem.shared.pages.components.Subpage
import com.otusfoss.core.designsystem.shared.settings.components.SettingPageRow
import com.otusfoss.core.designsystem.shared.settings.components.SettingToggleRow
import com.otusfoss.core.designsystem.shared.settings.components.SettingsSection
import com.otusfoss.mail.core.messages.domain.SendIdentity
import com.otusfoss.mail.core.messages.domain.signature
import com.otusfoss.mail.core.text.accountLabel
import com.otusfoss.mail.feature.compose.presentation.SignaturesState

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
        SettingToggleRow("Add to replies", inReplies, onInRepliesChange, icon = Res.drawable.symbol_reply)
        state.notice?.let { PageNote(it) }
        state.accountList.forEach { account ->
            val identities = state.identities.filter { it.accountId == account.id }
            if (identities.isNotEmpty()) {
                SettingsSection(accountLabel(listOf(account.name), state.accountList.size)) {
                    identities.forEach { identity ->
                        SettingPageRow(
                            identity.sender.address,
                            { onEdit(identity) },
                            description = identity.signature.preview.ifEmpty { "No signature" },
                            fadesDescription = true,
                        )
                    }
                }
            }
        }
    }
}
