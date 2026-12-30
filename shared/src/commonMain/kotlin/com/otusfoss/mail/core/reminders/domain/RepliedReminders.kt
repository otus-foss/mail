package com.otusfoss.mail.core.reminders.domain

import kotlin.time.Clock
import kotlin.time.Instant

/**
 * Drops the reminders for sent mail that somebody answered, or that is gone, whether they still
 * wait or the mail already came back. It asks [replies] only about mail with such a reminder, once
 * the mail went out: until then the server holds it, and nobody can have answered.
 */
class RepliedReminders(
    private val reminders: Reminders,
    private val replies: ReplyLookup,
    private val now: () -> Instant = { Clock.System.now() },
) {
    /**
     * Run it when new mail arrived; [ended] hears of each reminder that goes. It asks for each login
     * at once. A lookup that fails leaves the reminder for the next one.
     */
    suspend fun check(ended: suspend (Reminder) -> Unit) {
        reminders
            .load()
            .values
            .mapNotNull { reminder -> reminder.sentReason()?.let { reminder to it } }
            .groupBy { (reminder, _) -> reminder.loginId }
            .forEach { (loginId, waiting) ->
                val reasons = waiting.associate { (reminder, reason) -> reminder.mail to reason }
                val findings = replies.findAll(loginId, reasons)
                waiting
                    .map { (reminder, _) -> reminder }
                    .filter { findings[it.mail] in ENDS }
                    .forEach { reminder ->
                        forget(reminder)
                        ended(reminder)
                    }
            }
    }

    /** Why this reminder waits for a reply; null when it does not, or its mail has yet to go out. */
    private fun Reminder.sentReason(): ReminderReason.NoReply? =
        (reason as? ReminderReason.NoReply)?.takeIf { it.sentAt <= now() }

    /** The mail may have come back or been opened while the server was asked, but not have a new reminder. */
    private suspend fun forget(reminder: Reminder) =
        reminders.change(reminder.mail) { kept -> kept.takeIf { it.reason != reminder.reason } }

    private companion object {
        /** What the server says once the mail waits for no reply any more. */
        val ENDS = setOf(ReplyFinding.Replied, ReplyFinding.Gone)
    }
}
