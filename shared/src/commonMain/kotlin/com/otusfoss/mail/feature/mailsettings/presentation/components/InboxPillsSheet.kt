package com.otusfoss.mail.feature.mailsettings.presentation.components

import androidx.compose.runtime.Composable
import com.otusfoss.core.designsystem.shared.selection.components.OrderedChoice
import com.otusfoss.core.designsystem.shared.selection.components.OrderedChoiceSheet
import com.otusfoss.mail.core.mailbox.pathText
import com.otusfoss.mail.core.settings.domain.InboxPill
import com.otusfoss.mail.core.settings.presentation.InboxPills
import com.otusfoss.mail.core.settings.presentation.icon
import com.otusfoss.mail.core.settings.presentation.label

/** Both the Inbox and Settings edit the same ordered row. */
@Composable
internal fun InboxPillsSheet(
    pills: InboxPills,
    onApply: (List<InboxPill>) -> Unit,
    onDismiss: () -> Unit,
) {
    val choices =
        InboxPill.Filter.entries.map { OrderedChoice(it, it.storageValue, it.label, it.icon, "Filters") } +
            pills.views.map { (view, name) -> OrderedChoice(view, view.storageValue, name, view.icon, "Views") } +
            pills.folders.map { folder ->
                OrderedChoice(
                    folder.pill,
                    folder.pill.storageValue,
                    folder.path.pathText(),
                    folder.icon,
                    folder.group,
                    folder.path,
                )
            }
    OrderedChoiceSheet("Pills", pills.pills, choices, InboxPill::storageValue, onApply, onDismiss)
}
