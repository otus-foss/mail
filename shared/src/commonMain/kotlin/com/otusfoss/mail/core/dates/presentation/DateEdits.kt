package com.otusfoss.mail.core.dates.presentation

import com.otusfoss.mail.core.messages.domain.MailMessage
import com.otusfoss.mail.core.messages.domain.isDated
import com.otusfoss.mail.core.messages.domain.threadMails
import com.otusfoss.mail.core.messages.presentation.EditObserver
import com.otusfoss.mail.core.messages.presentation.MailEdit
import com.otusfoss.mail.core.remoteimages.domain.MessageKey
import kotlinx.datetime.LocalDate

/**
 * Puts a ticket away once the user files its row from the top of the Inbox. Delete and Spam take
 * the row's mail, so they put away the tickets of the mail that stays in its conversation; what
 * they took needs no decision. A ticket comes back when the server refuses that very change or its
 * Undo takes it back, until the mail is filed again.
 */
internal class DateEdits(
    private val dates: MailDates,
    private val today: () -> LocalDate,
) : EditObserver {
    /** What edits put away and can still bring back. */
    private var filed = emptyList<Filed>()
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
        val keeps = edit.message.key == keeping
        // A mark or a label files nothing.
        if (edit.leaves == null && !keeps) return
        filed = filed.filterNot { it.edit.sharesMail(edit) }
        if (edit.message.isDated) filed += Filed(edit, putAway(edit))
    }

    override fun settled(
        edit: MailEdit,
        kept: Boolean,
    ) {
        if (!kept) bringBack(filed.find { it.edit === edit })
    }

    override fun reverted(edit: MailEdit) {
        // An Undo shows its move again, as a new edit of the same row.
        if (edit.leaves != null) bringBack(filed.find { it.edit.message == edit.message })
    }

    private fun putAway(edit: MailEdit): () -> Unit {
        val mails = edit.message.threadMails
        val staying = if (edit.discards) mails.filterNot { it.emailId in edit.emailIds } else mails
        return dates.putAwayTickets(edit.message, today(), staying)
    }

    private fun bringBack(entry: Filed?) {
        if (entry == null) return
        filed -= entry
        entry.restore()
    }

    private fun MailEdit.sharesMail(other: MailEdit): Boolean =
        message.location.accountId == other.message.location.accountId && emailIds.any(other.emailIds::contains)

    private val MailMessage.key: MessageKey get() = MessageKey(location.accountId, id)

    private class Filed(
        val edit: MailEdit,
        val restore: () -> Unit,
    )
}
