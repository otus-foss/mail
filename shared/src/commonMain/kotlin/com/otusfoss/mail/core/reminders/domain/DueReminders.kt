package com.otusfoss.mail.core.reminders.domain

import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlin.time.Clock
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant

/** A mail that just came back, for its notification. */
data class ReturnedMail(
    val reminder: Reminder,
    val mail: RemindedMail,
)

/**
 * Brings back the mail whose time has come, as [rules] decide. Only the clock counts, so a time
 * that passed while the phone was off is due at the next [check], and a clock set back makes one
 * wait again. [wake] asks the platform for the next check.
 */
class DueReminders(
    private val reminders: Reminders,
    private val rules: ReminderRules,
    private val now: () -> Instant = { Clock.System.now() },
    private val wake: (Instant) -> Unit = {},
) {
    private val turn = Mutex()

    /**
     * Hands each mail that comes back now to [notify], the one due first first, and drops the
     * reminders with nothing left to say. Each comes back once, also when two checks meet.
     */
    suspend fun check(notify: suspend (ReturnedMail) -> Unit) {
        turn.withLock {
            reminders
                .load()
                .values
                .filter { it.waits && it.at <= now() }
                .sortedBy { it.atMillis }
                .forEach { bringBack(it, notify) }
            nextCheck()?.let(wake)
        }
    }

    private suspend fun bringBack(
        reminder: Reminder,
        notify: suspend (ReturnedMail) -> Unit,
    ) {
        val outcome = rules.atDueTime(reminder)
        // The user may have moved or dropped it while the server was asked.
        if (outcome == DueOutcome.Undecided || reminders.load()[reminder.mail] != reminder) return
        val mail = (outcome as? DueOutcome.Returns)?.mail
        // Notifying first: a process that ends in between shows the same notification again, not none.
        mail?.let { notify(ReturnedMail(reminder, it)) }
        val returned =
            mail?.let {
                reminder.copy(
                    threadId = it.threadId.ifEmpty { reminder.threadId },
                    back = ReminderReturn(now().toEpochMilliseconds(), it.inInbox),
                )
            }
        reminders.change(reminder.mail) { kept -> if (kept == reminder) returned else kept }
    }

    /** The next due time, or a little later when a due mail could not be looked up now. */
    private suspend fun nextCheck(): Instant? =
        reminders
            .load()
            .values
            .filter { it.waits }
            .minOfOrNull { if (it.at <= now()) now() + RETRY else it.at }

    private companion object {
        val RETRY = 15.minutes
    }
}
