package com.otusfoss.mail.feature.inbox.presentation.components

import com.otusfoss.mail.core.dates.domain.DatedMail
import com.otusfoss.mail.core.messages.domain.MailAction
import com.otusfoss.mail.core.messages.domain.MailMessage
import com.otusfoss.mail.core.messages.presentation.MessageActions
import com.otusfoss.mail.core.messages.presentation.actions.ActionSubject
import com.otusfoss.mail.core.messages.presentation.actions.ChooseFolder
import com.otusfoss.mail.core.messages.presentation.actions.offer

/**
 * What message rows do when touched. [actions] supply their swipes, a Move swipe opening its
 * folders through [chooseFolder], and a long press toggles a row in or out of the [selected] rows.
 * While any row is selected a tap toggles too; otherwise it runs [onOpen]. Dragging after a long
 * press replaces the selection through [onSelect]. A tap on a row's date pill runs [onDate].
 */
internal class RowGestures(
    val actions: MessageActions?,
    val selected: List<MailMessage>,
    val chooseFolder: ChooseFolder,
    val onToggle: (MailMessage) -> Unit,
    val onSelect: (Set<String>) -> Unit,
    val onOpen: (MailMessage) -> Unit,
    val onDate: (MailMessage, DatedMail) -> Unit = { _, _ -> },
) {
    val selectedIds: Set<String> = selected.map { it.id }.toSet()

    fun tap(message: MailMessage) = if (selectedIds.isEmpty()) onOpen(message) else onToggle(message)

    /**
     * What a swipe on [message] acts on: the row itself while nothing is selected, every selected
     * row when it is one of them, and nothing while other rows are selected, so that row stays still.
     */
    fun swiped(message: MailMessage): List<MailMessage>? =
        when {
            selected.isEmpty() -> listOf(message)
            message.id in selectedIds -> selected
            else -> null
        }

    /** Marks [message] read once its code is copied, as the alert's Copy code does; mail already [read] stays. */
    fun codeCopied(
        message: MailMessage,
        read: Boolean,
    ) {
        if (!read) ActionSubject(actions, listOf(message)).offer(MailAction.Read)?.run()
    }
}
