package com.otusfoss.mail.core.dates.presentation

import com.otusfoss.mail.core.dates.domain.DateKind
import com.otusfoss.mail.core.dates.domain.DateRecord
import com.otusfoss.mail.core.dates.domain.DateSource
import com.otusfoss.mail.core.dates.domain.MailDate
import com.otusfoss.mail.core.dates.domain.conversationDate
import com.otusfoss.mail.core.mailbox.MailboxRole
import com.otusfoss.mail.core.messages.domain.MessageFolder
import com.otusfoss.mail.core.remoteimages.domain.MessageKey
import kotlinx.datetime.LocalDate

/** A made-up mail's words about an event on [day] of March 2027. */
internal fun said(day: Int) =
    MailDate(DateKind.Event, LocalDate(2027, 3, day), source = DateSource.Words("on that day", 3, 8))

/** A conversation in the Inbox, its [mails] given oldest first, as [dates] holds them. */
internal class Conversation(
    vararg mails: Pair<String, DateRecord>,
    val dates: MailDates = MailDates { true },
) {
    private val order = mutableListOf<String>()

    init {
        mails.forEach { (id, record) -> arrives(id, record) }
    }

    fun arrives(
        id: String,
        record: DateRecord,
    ) {
        order += id
        dates.add("ada", mapOf(id to record.copy(arrived = order.size.toLong())))
    }

    /** The mail and the day of March the conversation names on [today]. */
    fun on(today: Int): Pair<String, Int>? {
        val inbox = MailboxRole.Inbox
        return conversationDate(
            order.asReversed().map { MessageKey("ada", it) to setOf(inbox.wire) },
            mapOf(inbox.wire to MessageFolder(inbox.wire, listOf(inbox.title), inbox)),
            LocalDate(2027, 3, today),
            dates::speaksFor,
        ) { dates[it] }?.let { it.mail.emailId to it.date.day.day }
    }
}

/** Every order in which these can arrive. */
internal fun <T> List<T>.orders(): List<List<T>> =
    if (size < 2) listOf(this) else flatMap { first -> (this - first).orders().map { listOf(first) + it } }
