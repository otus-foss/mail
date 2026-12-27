package com.otusfoss.mail.feature.compose.domain

import com.otusfoss.mail.core.mail.EmailAddressKey
import com.otusfoss.mail.core.messages.domain.Draft
import com.otusfoss.mail.core.messages.domain.MailSender
import com.otusfoss.mail.core.messages.domain.ReplyWait
import com.otusfoss.mail.core.messages.domain.SentMessage
import com.otusfoss.mail.core.messages.domain.instantAhead
import com.otusfoss.mail.core.messages.domain.remindAt
import com.otusfoss.mail.core.reminders.domain.Reminder
import com.otusfoss.mail.core.reminders.domain.ReminderReason
import com.otusfoss.mail.core.reminders.domain.Reminders
import com.otusfoss.mail.core.remoteimages.domain.MessageKey
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Instant

/**
 * Sets the [reminders] of messages the server has. A message whose reminder could not be set stays
 * in [entries] with that reminder alone, so only setting it is tried again, also after a restart.
 */
internal class OutboxReminders(
    private val entries: OutboxEntries,
    private val reminders: Reminders?,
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

    /** How long [message] waits for a reply, whether its reminder is set or still to set; null without one. */
    suspend fun replyWait(message: SentMessage): ReplyWait? {
        val unset = entries.all().firstNotNullOfOrNull { entry -> entry.reminder?.takeIf { it.mail == message.mail } }
        val reminder = unset ?: reminders?.load()?.get(message.mail)
        return (reminder?.reason as? ReminderReason.NoReply)?.wait
    }

    /**
     * Drops the reminder of [message], whose send was canceled. The one the user had set on the
     * draft, which this replaced, comes back.
     */
    suspend fun forget(message: SentMessage) {
        entries.removeIf { it.onlyReminds && it.reminder?.mail == message.mail }
        reminders?.change(message.mail) { kept ->
            when (val reason = kept.reason) {
                is ReminderReason.NoReply -> reason.replaced?.copy(loginId = kept.loginId, emailId = kept.emailId)
                else -> kept
            }
        }
    }

    private suspend fun set(entry: OutboxEntry): Boolean {
        val reminder = entry.reminder
        if (reminder == null || reminders == null) return true
        return failSafe { Result.success(reminders.set(reminder.replacing(reminders.load()[reminder.mail]))) }
            .getOrDefault(false)
    }
}

/** This wait for a reply, keeping the reminder the user set that it takes the place of. */
private fun Reminder.replacing(earlier: Reminder?): Reminder {
    val reason = reason as? ReminderReason.NoReply ?: return this
    val asked =
        when (val before = earlier?.reason) {
            is ReminderReason.NoReply -> before.replaced
            ReminderReason.Asked -> earlier
            null -> null
        }
    return copy(reason = reason.copy(replaced = asked))
}

/**
 * This message with the reminder it asked for, now that the server took its copy [emailId] at
 * [submitted]. A scheduled message waits from its own time, and one the server holds for Undo from
 * [released], when it goes out. Without a wait, or without the copy's id, there is nothing to set;
 * Mail's sender always names the copy before it submits it.
 */
internal fun OutboxEntry.reminding(
    emailId: String?,
    submitted: Instant,
    released: Instant? = null,
): OutboxEntry {
    if (replyWait == null || emailId == null) return this
    val zone = TimeZone.currentSystemDefault()
    val sentAt = sendAt?.takeIf { holdsUntil(it, submitted) } ?: released ?: submitted
    val remindAt = replyWait.remindAt(sentAt.toLocalDateTime(zone)).instantAhead(sentAt, zone)
    return copy(
        reminder =
            Reminder(
                draft.accountId,
                emailId,
                remindAt.toEpochMilliseconds(),
                setMillis = submitted.toEpochMilliseconds(),
                reason =
                    ReminderReason.NoReply(
                        draft.messageId,
                        draft.awaited,
                        sentAt.toEpochMilliseconds(),
                        replyWait,
                    ),
            ),
    )
}

/** Who can reply: every recipient but the sender's own address, unless the mail goes nowhere else. */
private val Draft.awaited: List<MailSender>
    get() =
        (to + cc + bcc).distinctBy { EmailAddressKey(it.address) }.let { all ->
            all
                .filterNot {
                    EmailAddressKey(it.address) ==
                        from?.let { own ->
                            EmailAddressKey(own.address)
                        }
                }.ifEmpty { all }
        }

/** [reminding] for a message a lookup found on the server, by the copy its earlier try stored. */
internal fun OutboxEntry.remindingFound(): OutboxEntry {
    val copy = storedCopy ?: return this
    val stored = Instant.fromEpochMilliseconds(copy.atMillis)
    // A held message went out when its Undo window ended, which [due] is within a moment.
    return reminding(copy.emailId, stored, released = maxOf(stored, due))
}

private val SentMessage.mail: MessageKey get() = MessageKey(accountId, emailId)
