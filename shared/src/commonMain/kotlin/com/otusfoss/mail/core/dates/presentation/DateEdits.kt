package com.otusfoss.mail.core.dates.presentation

import com.otusfoss.mail.core.messages.domain.MailMessage
import com.otusfoss.mail.core.messages.domain.isDated
import com.otusfoss.mail.core.messages.domain.threadMails
import com.otusfoss.mail.core.messages.presentation.EditObserver
import com.otusfoss.mail.core.messages.presentation.MailEdit
import kotlinx.datetime.LocalDate

/**
 * Puts a ticket away once the user files its row from the top of the Inbox. Delete and Spam take
 * the row's mail, so they put away the tickets of the mail that stays in its conversation; what
 * they took needs no decision. A ticket comes back when the server refuses that very change or its
 * Undo takes it back, until the mail is filed again. One that Read later put away also comes back
 * as the mail is taken out of Read later.
 */
internal class DateEdits(
    private val dates: MailDates,
    private val today: () -> LocalDate,
) : EditObserver {
    /** What edits put away and can still bring back. */
    private var filed = emptyList<Filed>()

    /** What a removal from Read later brings back once the server keeps it. */
    private val returning = mutableMapOf<MailEdit, List<Filed>>()

    /** Whether the Read later change that is running saves or takes out; null outside one. */
    private var saving: Boolean? = null

    /** Puts the tickets of [message] away now; calling the result takes that back. */
    fun putAway(message: MailMessage): () -> Unit = dates.putAwayTickets(message, today())

    /** Runs [apply], which [saves] a message to Read later or takes it out. */
    fun readLater(
        saves: Boolean,
        apply: () -> Unit,
    ) {
        saving = saves
        apply()
        saving = null
    }

    override fun shown(edit: MailEdit) {
        // A mark or a label files nothing.
        if (edit.leaves == null && saving == null) return
        val earlier = filed.filter { it.edit.sharesMail(edit) }
        filed -= earlier.toSet()
        when {
            saving == false -> returning[edit] = earlier.filter { it.readLater }
            edit.message.isDated -> filed += Filed(edit, readLater = saving == true, putAway(edit))
        }
    }

    override fun settled(
        edit: MailEdit,
        kept: Boolean,
    ) {
        val back = returning.remove(edit)
        when {
            back == null -> if (!kept) bringBack(filed.find { it.edit === edit })
            kept -> back.forEach { it.restore() }
            else -> filed += back
        }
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

    private class Filed(
        val edit: MailEdit,
        val readLater: Boolean,
        val restore: () -> Unit,
    )
}
