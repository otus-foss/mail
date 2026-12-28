package com.otusfoss.mail.core.dates.presentation

import com.otusfoss.mail.core.dates.domain.AwayBy
import com.otusfoss.mail.core.messages.domain.MailMessage
import com.otusfoss.mail.core.messages.domain.MailScope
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
 *
 * Delete and Spam on Upcoming ask for the row to go for good, so there they take the coming dates off
 * the mail that stays, as Remove date does. Undo and a refusal give them back, also a refusal that comes
 * after a restart, which [MailDates.moveRefused] sees to.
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
    fun putAway(
        message: MailMessage,
        unsaved: () -> Unit = {},
    ): () -> Unit = dates.putAwayTickets(message, today(), unsaved = unsaved) ?: {}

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
        val removes = edit.discards && edit.leaves == MailScope.Upcoming
        val restore =
            when {
                removes -> removeComing(edit)
                ticket -> putAway(edit)
                else -> null
            }
        if (restore != null || returns.isNotEmpty() || earlier.any { it.returns.isNotEmpty() }) {
            filed = (filed + Filed(edit, returns, restore)).takeLast(MOST_FILED)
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

    private fun putAway(edit: MailEdit): (() -> Unit)? {
        val staying = if (edit.discards) edit.staying else edit.message.threadMails
        val by = if (saving == true) AwayBy.ReadLater else AwayBy.Filing
        return dates.putAwayTickets(edit.message, today(), staying, by)
    }

    /**
     * Removes the dates of the mail that stays and has one from today on; calling the result undoes that.
     * Null when there is none.
     */
    private fun removeComing(edit: MailEdit): (() -> Unit)? {
        val day = today()
        val coming = edit.staying.filter { mail -> dates[mail].any { it.day >= day } }
        return if (coming.isEmpty()) null else dates.removeAll(coming, with = edit.emailIds)
    }

    /** The mails of the row's conversation that a change which takes mail away leaves where they are. */
    private val MailEdit.staying: List<MessageKey>
        get() = message.threadMails.filterNot { it.emailId in emailIds }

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

    private companion object {
        /** An Undo is offered for moments, so it never needs an older change than these. */
        const val MOST_FILED = 64
    }
}
