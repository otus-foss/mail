package com.otusfoss.mail.core.dates.presentation

import com.otusfoss.mail.core.dates.domain.AwayBy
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
 * Undo takes it back, until the mail is filed again. One that Read later put away also comes back
 * once the server keeps the mail taken out of Read later, unless a newer change filed it again. Its
 * decision says that Read later did it, so this also works after a restart.
 */
internal class DateEdits(
    private val dates: MailDates,
    private val today: () -> LocalDate,
) : EditObserver {
    /** The changes that filed mail and can still move a ticket, the oldest first. */
    private var filed = emptyList<Filed>()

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
        // A newer change takes over what an earlier one put away. A removal from Read later waits on,
        // since it holds again when the newer change is refused.
        filed -= earlier.filter { it.returns.isEmpty() }.toSet()
        val returns = if (saving == false) dates.savedForLater(edit.message.threadMails) else emptyList()
        val ticket = saving != false && edit.message.isDated
        if (ticket || returns.isNotEmpty() || earlier.any { it.returns.isNotEmpty() }) {
            filed += Filed(edit, returns, restore = edit.takeIf { ticket }?.let(::putAway))
        }
    }

    override fun settled(
        edit: MailEdit,
        kept: Boolean,
    ) {
        val entry = filed.find { it.edit === edit } ?: return
        if (kept) {
            entry.kept = true
            returnTickets()
        } else {
            bringBack(entry)
        }
    }

    override fun reverted(edit: MailEdit) {
        // An Undo shows its move again, as a new edit of the same row.
        if (edit.leaves != null) filed.findLast { it.edit.message == edit.message }?.let(::bringBack)
    }

    private fun putAway(edit: MailEdit): () -> Unit {
        val mails = edit.message.threadMails
        val staying = if (edit.discards) mails.filterNot { it.emailId in edit.emailIds } else mails
        val by = if (saving == true) AwayBy.ReadLater else AwayBy.Filing
        return dates.putAwayTickets(edit.message, today(), staying, by)
    }

    private fun bringBack(entry: Filed) {
        filed -= entry
        entry.restore?.invoke()
        returnTickets()
    }

    /** Brings back what Read later put away, for each removal the server kept that is still the newest. */
    private fun returnTickets() {
        val due =
            filed.filterIndexed { at, entry ->
                entry.kept && entry.returns.isNotEmpty() && filed.drop(at + 1).none { it.edit.sharesMail(entry.edit) }
            }
        if (due.isEmpty()) return
        dates.takeFromReadLater(due.flatMap { it.returns })
        // An earlier removal of the same mail has nothing left to bring back.
        filed -=
            filed
                .filter { other -> other.returns.isNotEmpty() && due.any { it.edit.sharesMail(other.edit) } }
                .toSet()
    }

    private fun MailEdit.sharesMail(other: MailEdit): Boolean =
        message.location.accountId == other.message.location.accountId && emailIds.any(other.emailIds::contains)

    /** One change that filed mail: what it put away, and the mails it takes out of Read later. */
    private class Filed(
        val edit: MailEdit,
        val returns: List<MessageKey>,
        val restore: (() -> Unit)?,
    ) {
        /** Whether the server saved the change. */
        var kept = false
    }
}
