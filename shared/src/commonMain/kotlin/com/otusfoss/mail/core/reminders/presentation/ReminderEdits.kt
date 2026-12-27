package com.otusfoss.mail.core.reminders.presentation

import com.otusfoss.mail.core.messages.domain.MailScope
import com.otusfoss.mail.core.messages.presentation.EditObserver
import com.otusfoss.mail.core.messages.presentation.MailEdit
import com.otusfoss.mail.core.reminders.domain.Reminder
import com.otusfoss.mail.core.reminders.domain.ReminderReason
import com.otusfoss.mail.core.reminders.domain.Reminders
import com.otusfoss.mail.core.reminders.domain.drop
import com.otusfoss.mail.core.reminders.domain.isAbout
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Drops the reminders of mail the user discards, and of mail that came back once it leaves the
 * Inbox's list, [inboxScope]. They return with the mail when the server refuses the change or Undo
 * takes it back. Saves run in [work], in the order of the edits.
 */
internal class ReminderEdits(
    private val reminders: Reminders,
    private val work: CoroutineScope,
    private val inboxScope: () -> MailScope,
) : EditObserver {
    private val turn = Mutex()
    private var dropped = emptyList<Dropped>()

    override fun shown(edit: MailEdit) {
        val leavesInbox = edit.leaves == inboxScope()
        if (edit.discards || leavesInbox) {
            inTurn {
                val ended =
                    reminders.load().values.filter { it.isPartOf(edit) && (edit.discards || !it.waits) }
                // An earlier edit like this one can no longer be undone once the mail is filed again.
                dropped = dropped.filterNot { it.edit.isLike(edit) }
                if (ended.isNotEmpty()) dropped = dropped + Dropped(edit, ended)
                ended.forEach { reminders.drop(it.mail) }
            }
        }
    }

    override fun settled(
        edit: MailEdit,
        kept: Boolean,
    ) {
        if (!kept) reverted(edit)
    }

    override fun reverted(edit: MailEdit) =
        inTurn {
            val (back, others) = dropped.partition { it.edit.isLike(edit) }
            dropped = others
            val newer = reminders.load().keys
            back.flatMap { it.reminders }.filter { it.mail !in newer }.forEach { reminders.set(it) }
        }

    private fun inTurn(change: suspend () -> Unit) {
        work.launch { turn.withLock { change() } }
    }

    /** The [reminders] that [edit] ended, which only taking back that edit restores. */
    private class Dropped(
        val edit: MailEdit,
        val reminders: List<Reminder>,
    )
}

/** Whether both edits do the same to the same mail. An Undo may describe the edit it takes back anew. */
private fun MailEdit.isLike(other: MailEdit): Boolean =
    message.location.accountId == other.message.location.accountId &&
        emailIds == other.emailIds &&
        leaves == other.leaves &&
        discards == other.discards

/**
 * A row that leaves its list takes its whole conversation along; other edits only change their own
 * emails. A reply check of discarded mail follows its own email, which deleting a row can leave.
 */
private fun Reminder.isPartOf(edit: MailEdit): Boolean =
    if (edit.leaves != null && (reason == ReminderReason.Asked || !edit.discards)) {
        isAbout(edit.message)
    } else {
        loginId == edit.message.location.accountId && emailId in edit.emailIds
    }
