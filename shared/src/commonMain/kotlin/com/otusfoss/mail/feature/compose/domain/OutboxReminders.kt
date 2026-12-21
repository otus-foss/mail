package com.otusfoss.mail.feature.compose.domain

import com.otusfoss.mail.core.messages.domain.ReplyReminder
import com.otusfoss.mail.core.messages.domain.ReplyReminders
import com.otusfoss.mail.core.messages.domain.SentMessage
import com.otusfoss.mail.core.messages.domain.remindAt
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Instant

/**
 * Sets the [reminders] of messages the server has. A message whose reminder could not be set stays
 * in [entries] with that reminder alone, so only setting it is tried again, also after a restart.
 */
internal class OutboxReminders(
    private val entries: OutboxEntries,
    private val reminders: ReplyReminders?,
) {
    /** Lets [entry], whose message went, leave once its reminder is set. */
    suspend fun leave(entry: OutboxEntry) {
        val left = entry.copy(held = null, withdrawn = false, sendNow = false, problem = null)
        if (set(entry)) entries.remove(entry.id) else entries.replace(left)
    }

    /**
     * Keeps [entry], which the server holds for Undo, and sets its reminder now, since the message
     * goes without the app from here on.
     */
    suspend fun hold(entry: OutboxEntry) {
        entries.replace(entry)
        if (entry.reminder != null && set(entry)) entries.replace(entry.copy(reminder = null))
    }

    /** Tries again to set a reminder [entry] still has. */
    suspend fun retry(entry: OutboxEntry) = if (entry.held == null) leave(entry) else hold(entry)

    /** The reminder set, or still to set, for [message]. */
    suspend fun find(message: SentMessage): ReplyReminder? =
        entries.all().firstNotNullOfOrNull { entry -> entry.reminder?.takeIf { it.isFor(message) } }
            ?: reminders?.find(message.accountId, message.emailId)

    /** Drops the reminder of [message], whose send was canceled. */
    suspend fun forget(message: SentMessage) {
        entries.removeIf { entry -> entry.onlyReminds && entry.reminder?.isFor(message) == true }
        reminders?.forget(message.accountId, message.emailId)
    }

    private suspend fun set(entry: OutboxEntry): Boolean {
        val reminder = entry.reminder ?: return true
        return reminders == null || failSafe { reminders.remind(reminder) }.isSuccess
    }
}

/**
 * This message with the reminder it asked for, now that the server took its copy [emailId] at
 * [submitted]. A scheduled message waits from its own time. Without a wait, or without the copy's
 * id, there is nothing to set; Mail's sender always names the copy before it submits it.
 */
internal fun OutboxEntry.reminding(
    emailId: String?,
    submitted: Instant,
): OutboxEntry {
    if (replyWait == null || emailId == null) return this
    val zone = TimeZone.currentSystemDefault()
    val sentAt = sendAt?.takeIf { holdsUntil(it, submitted) } ?: submitted
    val remindAt = replyWait.remindAt(sentAt.toLocalDateTime(zone)).toInstant(zone)
    return copy(
        reminder =
            ReplyReminder(
                draft.accountId,
                emailId,
                draft.messageId,
                (draft.to + draft.cc + draft.bcc).distinct(),
                sentAt.toEpochMilliseconds(),
                remindAt.toEpochMilliseconds(),
                replyWait,
            ),
    )
}

/** [reminding] for a message a lookup found on the server, by the copy its earlier try stored. */
internal fun OutboxEntry.remindingFound(): OutboxEntry {
    val copy = storedCopy ?: return this
    return reminding(copy.emailId, Instant.fromEpochMilliseconds(copy.atMillis))
}

private fun ReplyReminder.isFor(message: SentMessage) = accountId == message.accountId && emailId == message.emailId
