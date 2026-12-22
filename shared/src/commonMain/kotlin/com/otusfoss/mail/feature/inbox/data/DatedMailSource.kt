package com.otusfoss.mail.feature.inbox.data

import com.otusfoss.mail.core.dates.domain.MailDate
import com.otusfoss.mail.core.dates.domain.MailStatement
import com.otusfoss.mail.core.dates.domain.conversationDate
import com.otusfoss.mail.core.messages.domain.MailMessage
import com.otusfoss.mail.core.messages.domain.MailScope
import com.otusfoss.mail.core.messages.domain.MessageFolder
import com.otusfoss.mail.core.messages.domain.RowPlacement
import com.otusfoss.mail.core.messages.domain.byMail
import com.otusfoss.mail.core.messages.domain.listedQuietly
import com.otusfoss.mail.core.messages.domain.threadMailboxes
import com.otusfoss.mail.core.messages.domain.threadMails
import com.otusfoss.mail.core.remoteimages.domain.MessageKey
import com.otusfoss.mail.feature.inbox.domain.InboxSnapshot
import com.otusfoss.mail.feature.inbox.domain.MailQuery
import com.otusfoss.mail.feature.inbox.domain.MailSource
import com.otusfoss.mail.feature.inbox.domain.upcomingFirst
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime
import kotlinx.datetime.atTime
import kotlinx.datetime.plus

/** The dates in mail as a list's source reads them. */
interface ListDates {
    /** The mails with an event on one of [days]; none while the switch is off. */
    fun withEventOn(days: ClosedRange<LocalDate>): Set<MessageKey>

    /** The mails with a date of any kind on [day] or later; none while the switch is off. */
    fun withDateFrom(day: LocalDate): Set<MessageKey>

    /** Every date of [mail], past ones too; none while the switch is off. */
    fun dates(mail: MessageKey): List<MailDate>

    /** The tickets, bookings, and appointments among the dates of [mail]. */
    fun events(mail: MessageKey): List<MailDate>

    /** What [mail] says to its conversation. */
    fun speaksFor(mail: MessageKey): MailStatement

    /** The day up to which the user put the tickets of [mail] away, if ever. */
    fun putAway(mail: MessageKey): LocalDate?

    /** Whether the user chose the dates of [mail] and has not put it away since. */
    fun changed(mail: MessageKey): Boolean

    /** Shows the dates saved on the device, once per process; a caller waits until it is done. */
    suspend fun load()

    /** Drops what is kept of [mails], which the server no longer has. */
    suspend fun gone(mails: Set<MessageKey>)
}

/**
 * [source] once the [dates] saved on the device are there, so that rows have their date pills from
 * the start. The Inbox's own list, [ownScope] without a filter, also gets on top the conversations
 * with a ticket today or tomorrow, from every folder that counts, the soonest first. [folders]
 * gives each login's folders by id, and [today] is the phone's day.
 */
class DatedMailSource(
    private val source: MailSource,
    private val dates: ListDates,
    private val folders: suspend (loginId: String) -> Map<String, MessageFolder>,
    private val today: () -> LocalDate,
    private val ownScope: () -> MailScope?,
) : MailSource by source {
    override suspend fun messages(
        scope: MailScope,
        query: MailQuery,
    ): InboxSnapshot = dated(scope, query, cached = false) { source.messages(scope, query) }

    override suspend fun cached(
        scope: MailScope,
        query: MailQuery,
    ): InboxSnapshot = dated(scope, query, cached = true) { source.cached(scope, query) }

    override suspend fun more(
        scope: MailScope,
        query: MailQuery,
    ): InboxSnapshot = dated(scope, query, cached = false) { source.more(scope, query) }

    private suspend fun dated(
        scope: MailScope,
        query: MailQuery,
        cached: Boolean,
        list: suspend () -> InboxSnapshot,
    ): InboxSnapshot =
        coroutineScope {
            val saved = launch { dates.load() }
            val snapshot = list()
            saved.join()
            if (scope == ownScope() && query == MailQuery()) snapshot.withTickets(cached) else snapshot
        }

    private suspend fun InboxSnapshot.withTickets(cached: Boolean): InboxSnapshot {
        val now = today()
        val days = now..now.plus(1, DateTimeUnit.DAY)
        val coming = dates.withEventOn(days)
        if (coming.isEmpty()) return this
        // A row listed quietly may not go on top, so it must not keep its conversation's ticket off it.
        val (quiet, open) = messages.partition { it.listedQuietly }
        val listed = open.flatMap { it.threadMails }.toSet()
        val beyond = rowsBeyond(coming - listed, cached).filterNot { found -> open.any { it.sharesThread(found) } }
        val counting = coming.map { it.loginId }.distinct().associateWith { folders(it) }
        val onTop = { row: MailMessage ->
            row.takeIf { it.threadMails.any(coming::contains) }?.onTop(counting[row.location.accountId].orEmpty(), days)
        }
        val tickets = beyond.mapNotNull(onTop)
        val below = quiet.filterNot { row -> tickets.any { it.sharesThread(row) } }
        return copy(messages = (open.map { onTop(it) ?: it } + below + tickets).upcomingFirst())
    }

    private suspend fun rowsBeyond(
        missing: Set<MessageKey>,
        cached: Boolean,
    ): List<MailMessage> {
        if (missing.isEmpty()) return emptyList()
        val found = source.rowsOf(missing, cached, listed = true)
        if (!cached) dates.gone(found.gone)
        return found.messages
    }

    /**
     * This row on top, when the event its conversation names is on one of [days] and was not put
     * away; else null. A day without a time comes before the day's times.
     */
    private fun MailMessage.onTop(
        folders: Map<String, MessageFolder>,
        days: ClosedRange<LocalDate>,
    ): MailMessage? {
        val away = threadMails.mapNotNull(dates::putAway).maxOrNull()
        // What was put away counts for the whole conversation, but not against a date changed since.
        val coming = { mail: MessageKey ->
            dates.events(mail).filter { away == null || it.day > away || dates.changed(mail) }
        }
        val event =
            takeUnless { listedQuietly }
                ?.let { conversationDate(byMail(threadMailboxes), folders, days.start, dates::speaksFor, coming)?.date }
                ?.takeIf { it.day in days }
        return event?.let {
            val at = it.day.atTime(it.time ?: LocalTime(0, 0))
            copy(placedBy = RowPlacement(at, upcoming = true, dated = true))
        }
    }
}

private fun MailMessage.sharesThread(other: MailMessage): Boolean {
    val thread = conversation?.threadId
    return location.accountId == other.location.accountId &&
        (id == other.id || (thread != null && thread == other.conversation?.threadId))
}
