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
     * Run it when new mail arrived; [ended] hears of each reminder that goes. A lookup that fails
     * leaves the reminder for the next one.
     */
    suspend fun check(ended: suspend (Reminder) -> Unit) {
        reminders
            .load()
            .values
            .forEach { reminder ->
                val reason = reminder.reason as? ReminderReason.NoReply ?: return@forEach
                if (reason.sentAt <= now() && isOver(reminder, reason)) {
                    forget(reminder)
                    ended(reminder)
                }
            }
    }

    private suspend fun isOver(
        reminder: Reminder,
        reason: ReminderReason.NoReply,
    ): Boolean =
        when (replies.find(reminder.mail, reason)) {
            ReplyFinding.Replied, ReplyFinding.Gone -> true
            ReplyFinding.NoReply, ReplyFinding.Unknown -> false
        }

    /** The mail may have come back or been opened while the server was asked, but not have a new reminder. */
    private suspend fun forget(reminder: Reminder) =
        reminders.change(reminder.mail) { kept -> kept.takeIf { it.reason != reminder.reason } }
}
