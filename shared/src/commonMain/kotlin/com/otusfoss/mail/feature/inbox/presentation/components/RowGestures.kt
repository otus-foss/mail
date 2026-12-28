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
 * folders through [chooseFolder]. Holding a row opens its [preview], and while any row is
 * [selected] a hold or a tap toggles the row in or out instead; otherwise a tap runs [onOpen]. On the
 * avatar both always toggle the row.
 * Dragging after a hold that toggled replaces the selection through [onSelect]. A tap on a row's
 * date pill runs [onDate].
 */
internal class RowGestures(
    val actions: MessageActions?,
    val selected: List<MailMessage>,
    val chooseFolder: ChooseFolder,
    val onToggle: (MailMessage) -> Unit,
    val onSelect: (Set<String>) -> Unit,
    val preview: PreviewHold,
    val onDate: (MailMessage, DatedMail) -> Unit = { _, _ -> },
    val onOpen: (MailMessage) -> Unit,
) {
    val selectedIds: Set<String> = selected.map { it.id }.toSet()

    fun tap(message: MailMessage) = if (selectedIds.isEmpty()) onOpen(message) else onToggle(message)

    /**
     * Whether holding [message] opens its preview. A draft has none, since a tap opens it in Write
     * rather than Read, so holding it still selects it. Neither has a row in Scheduled, which only
     * its Read view edits or sends.
     */
    private fun previews(message: MailMessage): Boolean =
        selected.isEmpty() && !message.attributes.draft && actions.selects()

    /** What holding [message]'s row does, in the list or [inSearch], whose rows never select; null for nothing. */
    fun hold(
        message: MailMessage,
        inSearch: Boolean = false,
    ): RowHold? {
        val toggle = { onToggle(message) }
        val select = toggle.takeIf { actions.selects() && !inSearch }
        return when {
            previews(message) -> RowHold({ preview.start(message, inSearch) }, PREVIEW, select)

            // A hold that could do nothing is not offered, so screen readers do not name one.
            inSearch || !actions.selects() -> null

            else -> RowHold(toggle, onSelect = select)
        }
    }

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

/**
 * What holding a row runs, [onHold], and what screen readers call it, [label]. A tap or a hold on the
 * row's avatar runs [onSelect]; null where rows never select.
 */
class RowHold(
    val onHold: () -> Unit,
    val label: String? = null,
    val onSelect: (() -> Unit)? = null,
)
