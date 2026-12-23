package com.otusfoss.mail.core.reminders.domain

import com.otusfoss.mail.core.messages.domain.MailSender
import com.otusfoss.mail.core.messages.domain.shownName

/** What becomes of a reminder when its time has come. */
sealed interface DueOutcome {
    /** [mail] is back at the top of the Inbox, with a notification. */
    data class Returns(
        val mail: RemindedMail,
    ) : DueOutcome

    /** Nothing is left to remind of, so the reminder goes without a word. */
    data object Dropped : DueOutcome

    /** Nobody can say yet, as offline for mail the device does not hold, so it is asked again. */
    data object Undecided : DueOutcome
}

/** Decides at its due time what becomes of a reminder, by its [ReminderReason]. */
class ReminderRules(
    private val replies: ReplyLookup,
    private val mails: RemindedMails,
) {
    suspend fun atDueTime(reminder: Reminder): DueOutcome =
        when (val reason = reminder.reason) {
            ReminderReason.Asked -> whileItExists(reminder)
            is ReminderReason.NoReply -> whileUnanswered(reminder, reason)
        }

    private suspend fun whileUnanswered(
        reminder: Reminder,
        reason: ReminderReason.NoReply,
    ): DueOutcome =
        when (replies.find(reminder.mail, reason)) {
            ReplyFinding.NoReply -> whileItExists(reminder)
            ReplyFinding.Replied, ReplyFinding.Gone -> DueOutcome.Dropped
            ReplyFinding.Unknown -> DueOutcome.Undecided
        }

    private suspend fun whileItExists(reminder: Reminder): DueOutcome =
        when (val lookup = mails.find(reminder)) {
            is MailLookup.Found -> DueOutcome.Returns(lookup.mail)
            MailLookup.Gone -> DueOutcome.Dropped
            MailLookup.Unknown -> DueOutcome.Undecided
        }
}

/** What the second line of a returned row says until the mail is opened. */
val ReminderReason.returnedLine: String
    get() =
        when (this) {
            ReminderReason.Asked -> "Reminder"
            is ReminderReason.NoReply -> "No reply from ${recipients.joined()}"
        }

/** Who the returned row shows because they have not replied; null when it shows its own sender. */
internal val ReminderReason.awaited: MailSender?
    get() =
        when (this) {
            ReminderReason.Asked -> null
            is ReminderReason.NoReply -> recipients.first()
        }

/** The first of these people, and how many more there are, as a row names several: "Mara König +2". */
private fun List<MailSender>.joined(): String {
    val others = size - 1
    return first().shownName + if (others > 0) " +$others" else ""
}
