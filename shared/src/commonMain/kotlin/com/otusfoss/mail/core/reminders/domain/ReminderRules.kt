package com.otusfoss.mail.core.reminders.domain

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
    private val mails: RemindedMails,
) {
    suspend fun atDueTime(reminder: Reminder): DueOutcome =
        when (reminder.reason) {
            ReminderReason.Asked -> whileItExists(reminder)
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
        }
