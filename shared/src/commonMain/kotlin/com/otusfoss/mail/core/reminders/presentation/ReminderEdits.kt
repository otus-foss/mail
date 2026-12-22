package com.otusfoss.mail.core.reminders.presentation

import com.otusfoss.mail.core.messages.domain.MailScope
import com.otusfoss.mail.core.messages.presentation.EditObserver
import com.otusfoss.mail.core.messages.presentation.MailEdit
import com.otusfoss.mail.core.reminders.domain.Reminder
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
    private var dropped = emptyList<Reminder>()

    override fun shown(edit: MailEdit) {
        val leavesInbox = edit.leaves == inboxScope()
        if (edit.discards || leavesInbox) {
            inTurn {
                val ended =
                    reminders.load().values.filter { it.isPartOf(edit) && (edit.discards || !it.waits) }
                dropped = dropped + ended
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
            val (back, others) = dropped.partition { it.isPartOf(edit) }
            dropped = others
            val newer = reminders.load().keys
            back.filter { it.mail !in newer }.forEach { reminders.set(it) }
        }

    private fun inTurn(change: suspend () -> Unit) {
        work.launch { turn.withLock { change() } }
    }
}

/** A row that leaves its list takes its whole conversation along; other edits only change their own emails. */
private fun Reminder.isPartOf(edit: MailEdit): Boolean =
    if (edit.leaves != null) {
        isAbout(edit.message)
    } else {
        loginId == edit.message.location.accountId && emailId in edit.emailIds
    }
