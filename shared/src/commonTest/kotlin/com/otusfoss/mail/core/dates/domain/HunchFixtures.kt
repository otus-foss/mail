package com.otusfoss.mail.core.dates.domain

import com.otusfoss.mail.core.mailbox.MailboxRole
import com.otusfoss.mail.core.messages.domain.MessageFolder
import com.otusfoss.mail.core.remoteimages.domain.MessageKey
import kotlinx.datetime.LocalDate
import kotlin.test.assertEquals

/** Mails, oldest first, that all arrive on [ARRIVED], and the date they are to name, or "" for none. */
internal class Conversation(
    val mails: List<String>,
    val expected: String,
)

internal fun shows(
    expected: String,
    vararg mails: String,
) = mails.map { Conversation(listOf(it), expected) }

internal fun none(vararg mails: String) = shows("", *mails)

/** Each of [later] answers the mail [first] on its own. */
internal fun stays(
    expected: String,
    first: String,
    vararg later: String,
) = later.map { Conversation(listOf(first, it), expected) }

internal fun goes(
    first: String,
    vararg later: String,
) = stays("", first, *later)

/** Reports every conversation that reads wrongly at once. */
internal fun verify(vararg groups: List<Conversation>) {
    val wrong =
        groups.flatMap { it }.mapNotNull {
            val found = read(listOfNotNull(shown(it.mails)))
            "${it.mails.last()} | expected '${it.expected}', read '$found'".takeIf { _ -> found != it.expected }
        }
    assertEquals("", wrong.joinToString("\n"))
}

/** The date the conversation of [mails], oldest first, names on the day they arrive. */
private fun shown(mails: List<String>): MailDate? {
    val arrived = LocalDate.parse(ARRIVED)
    val read = mails.map { DateMail("", listOf(it), arrived) }.asReversed()
    val byKey = read.indices.associateBy { MessageKey("ada", "$it") }
    val inbox = MessageFolder("inbox", listOf("Inbox"), MailboxRole.Inbox)
    return conversationDate(
        byKey.keys.map { it to setOf("inbox") },
        mapOf("inbox" to inbox),
        arrived,
        speaksFor = { key ->
            val mail = read[byKey.getValue(key)]
            MailStatement(findWrittenDates(mail), withdrawals = withdrawals(mail))
        },
    ) { findWrittenDates(read[byKey.getValue(it)]) }?.date
}
