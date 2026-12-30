package com.otusfoss.mail.feature.inbox.data

import com.otusfoss.mail.core.dates.domain.leg
import com.otusfoss.mail.core.dates.domain.record
import com.otusfoss.mail.core.mailbox.MailboxRole
import com.otusfoss.mail.core.messages.domain.MailScope
import com.otusfoss.mail.core.messages.domain.MessageFolder
import com.otusfoss.mail.feature.inbox.domain.InboxSnapshot
import com.otusfoss.mail.feature.inbox.domain.MailSource
import kotlinx.datetime.LocalDate

/** The day the phone is on: the 10th of March 2027, so [leg] 10 is today and 11 is tomorrow. */
internal val TICKET_DAY = LocalDate(2027, 3, 10)

internal const val TICKET_FOLDERS =
    """{"id": "a", "name": "Inbox", "role": "inbox"}, {"id": "r", "name": "Receipts"},
    {"id": "s", "name": "Sent", "role": "sent"}, {"id": "z", "name": "Archive", "role": "archive"},
    {"id": "t", "name": "Trash", "role": "trash"}, {"id": "j", "name": "Spam", "role": "junk"}"""

internal val FOLDERS_BY_ID =
    listOf(
        MessageFolder("a", listOf("Inbox"), MailboxRole.Inbox),
        MessageFolder("r", listOf("Receipts")),
        MessageFolder("s", listOf("Sent"), MailboxRole.Sent),
        MessageFolder("z", listOf("Archive"), MailboxRole.Archive),
        MessageFolder("t", listOf("Trash"), MailboxRole.Trash),
        MessageFolder("j", listOf("Spam"), MailboxRole.Junk),
    ).associateBy { it.id }

/** The record of a ticket for [day] of March 2027 at [hour]. */
internal fun ticket(
    day: Int,
    hour: Int? = 8,
) = record(0, leg(day, hour, booking = null))

/** [source] with the tickets of [dates] on top of the Inbox, on [TICKET_DAY] unless the phone is on [today]. */
internal fun ticketsOnTop(
    source: MailSource,
    dates: ListDates,
    today: () -> LocalDate = { TICKET_DAY },
) = DatedMailSource(source, dates, folders = { FOLDERS_BY_ID }, today) { MailScope.Inbox }

internal fun InboxSnapshot.emailIds() = messages.map { it.emailId }
