package com.otusfoss.mail.core.dates.presentation

import com.otusfoss.mail.core.messages.domain.MailMessage
import com.otusfoss.mail.core.messages.domain.isDated
import com.otusfoss.mail.core.messages.presentation.EditObserver
import com.otusfoss.mail.core.messages.presentation.MailEdit
import com.otusfoss.mail.core.remoteimages.domain.MessageKey
import kotlinx.datetime.LocalDate

/**
 * Puts a ticket away once the user files its row from the top of the Inbox: a move out of the
 * list, not to Trash or Spam. It comes back with the row when the server refuses the change or
 * Undo takes it back.
 */
internal class DateEdits(
    private val dates: MailDates,
    private val today: () -> LocalDate,
) : EditObserver {
    private val undos = mutableMapOf<MessageKey, () -> Unit>()
    private val filed = mutableSetOf<MailEdit>()
    private var keeping: MessageKey? = null

    /** Puts the tickets of [message] away now; calling the result takes that back. */
    fun putAway(message: MailMessage): () -> Unit = dates.putAwayTickets(message, today())

    /** Runs [save], which files [message] but keeps it where it is, and puts its tickets away too. */
    fun filing(
        message: MailMessage,
        save: () -> Unit,
    ) {
        keeping = message.key
        save()
        keeping = null
    }

    override fun shown(edit: MailEdit) {
        val message = edit.message
        if (message.isDated && (edit.takesOut || message.key == keeping)) {
            undos[message.key] = putAway(message)
            filed += edit
        }
    }

    override fun settled(
        edit: MailEdit,
        kept: Boolean,
    ) {
        if (filed.remove(edit) && !kept) restore(edit.message)
    }

    override fun reverted(edit: MailEdit) {
        if (edit.takesOut) restore(edit.message)
    }

    private fun restore(message: MailMessage) {
        undos.remove(message.key)?.invoke()
    }

    private val MailEdit.takesOut: Boolean get() = leaves != null && !discards

    private val MailMessage.key: MessageKey get() = MessageKey(location.accountId, id)
}
