package com.otusfoss.mail.core.reminders.domain

import com.otusfoss.mail.core.mailbox.MailboxRole
import com.otusfoss.mail.core.messages.domain.MailMessage
import com.otusfoss.mail.core.messages.domain.RowPlacement
import com.otusfoss.mail.core.messages.domain.lastReceived
import com.otusfoss.mail.core.messages.domain.memberMailboxes
import com.otusfoss.mail.core.messages.domain.toReceivedAt
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime

/** Whether [row] is the conversation of the reminder's mail, or its draft. */
internal fun Reminder.isAbout(row: MailMessage): Boolean =
    row.location.accountId == loginId &&
        (
            row.emailId == emailId ||
                (!draft && (emailId in row.memberMailboxes || isInThreadOf(row)))
        )

private fun Reminder.isInThreadOf(row: MailMessage): Boolean =
    threadId.isNotEmpty() && row.conversation?.threadId == threadId

/** Whether the reminder is for a draft that [row] shows as sent or scheduled, which leaves nothing to remind of. */
internal fun Reminder.isSentIn(row: MailMessage): Boolean =
    draft && isAbout(row) && (!row.attributes.draft || row.location.mailboxRole == MailboxRole.Scheduled)

/**
 * Whether the Inbox leaves [row] out while the reminder waits. Another email that arrived in the
 * conversation since the reminder was set shows it again, so a reply is never hidden. Sent mail that
 * waits for a reply hides nothing, since the user did not put its conversation away.
 */
internal fun Reminder.hides(
    row: MailMessage,
    zone: TimeZone,
): Boolean {
    val answered = row.emailId != emailId && row.received >= setAt.toLocalDateTime(zone).toReceivedAt()
    return waits && reason == ReminderReason.Asked && isAbout(row) && !answered
}

/**
 * Whether the reminder is the one Remind me shows and replaces for [message]. Waiting for a reply
 * concerns the sent mail alone, so another email of its conversation can have a reminder too.
 */
internal fun Reminder.isSetOn(message: MailMessage): Boolean =
    when (reason) {
        ReminderReason.Asked -> isAbout(message)
        is ReminderReason.NoReply -> loginId == message.location.accountId && emailId == message.emailId
    }

/**
 * This row at the place its [reminder] brought it back to, saying why until it is opened. A row
 * that newer mail already moved further up stays there, and one on top of the Inbox stays on top.
 */
internal fun MailMessage.returnedBy(
    reminder: Reminder,
    zone: TimeZone,
): MailMessage {
    val back = reminder.back ?: return this
    val at = back.at.toLocalDateTime(zone)
    return if (at.toReceivedAt() < lastReceived) {
        this
    } else {
        copy(
            placedBy = placedBy?.takeIf { it.onTopOfInbox } ?: RowPlacement(at),
            returnedLine = reminder.reason.returnedLine.takeUnless { back.opened },
            awaited = reminder.reason.awaited?.copy(accountKey = location.accountId),
        )
    }
}

/** This row without what a reminder changed about it, as a search of all mail shows it. */
internal fun MailMessage.unreminded(): MailMessage =
    if (placedBy == null) this else copy(placedBy = null, returnedLine = null, awaited = null)
