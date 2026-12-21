package com.otusfoss.mail.feature.folders.presentation.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.otusfoss.core.designsystem.resources.Res
import com.otusfoss.core.designsystem.resources.symbol_notifications
import com.otusfoss.core.designsystem.shared.selection.components.ChoiceOptions
import com.otusfoss.core.designsystem.shared.selection.components.ChoiceRow
import com.otusfoss.core.designsystem.shared.selection.components.ChoiceSheet
import com.otusfoss.core.designsystem.shared.settings.components.SettingRow
import com.otusfoss.core.designsystem.shared.settings.elements.ValueButton
import com.otusfoss.mail.core.mailbox.MailFolder
import com.otusfoss.mail.feature.folders.domain.NotifyLevel
import com.otusfoss.mail.feature.folders.domain.RuleAvailability
import com.otusfoss.mail.feature.folders.domain.folderNotifyLevel
import com.otusfoss.mail.feature.folders.domain.withFolderNotify
import com.otusfoss.mail.feature.folders.presentation.FolderRulesState
import com.otusfoss.mail.feature.folders.presentation.account
import com.otusfoss.mail.feature.folders.presentation.label

/**
 * How new mail in [folder] alerts on this phone. A level is a phone rule, "In folder → Notify",
 * which the Rules page lists too; Default removes it, so only inbox mail alerts.
 */
@Composable
internal fun FolderNotifyRow(
    folder: MailFolder,
    rules: FolderRulesState,
) {
    val account = rules.account(folder.accountId)?.takeIf { it.availability is RuleAvailability.Available } ?: return
    val current = account.mailRules.folderNotifyLevel(folder.id)
    var choosing by remember { mutableStateOf(false) }
    SettingRow("Notifications", { choosing = true }, icon = Res.drawable.symbol_notifications) {
        ValueButton(current?.label ?: "Default")
    }
    if (choosing) {
        ChoiceSheet(
            "Notifications",
            ChoiceOptions(listOf<NotifyLevel?>(null) + NotifyLevel.entries, current, default = null),
            row = { level ->
                ChoiceRow(
                    level?.label ?: "Default",
                    detail =
                        "Only the inbox alerts".takeIf {
                            level ==
                                null
                        },
                )
            },
            onSelect = { level ->
                choosing = false
                rules.submitRules(folder.accountId) { it.withFolderNotify(folder.id, level) }
            },
            onDismiss = { choosing = false },
        )
    }
}
