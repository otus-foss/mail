package com.otusfoss.mail.feature.inbox.data

import com.otusfoss.mail.core.dates.domain.MailDate
import com.otusfoss.mail.core.dates.domain.conversationDate
import com.otusfoss.mail.core.messages.domain.MailMessage
import com.otusfoss.mail.core.messages.domain.MailScope
import com.otusfoss.mail.core.messages.domain.MessageFolder
import com.otusfoss.mail.core.messages.domain.RowPlacement
import com.otusfoss.mail.core.messages.domain.byMail
import com.otusfoss.mail.core.messages.domain.lastReceived
import com.otusfoss.mail.core.messages.domain.threadMailboxes
import com.otusfoss.mail.feature.inbox.domain.InboxSnapshot
import com.otusfoss.mail.feature.inbox.domain.MailQuery
import com.otusfoss.mail.feature.inbox.domain.MailSource
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atTime

/**
 * [source] with the Upcoming page, [MailScope.Upcoming]: every conversation whose date is today or
 * later, of every kind, from every folder that counts, the soonest first. A conversation's date is
 * the one its strip shows, by each login's [folders] by id. A ticket the user put away stays until
 * its day is over. See docs/dates.md.
 */
class UpcomingSource(
    source: MailSource,
    private val dates: ListDates,
    private val folders: suspend (loginId: String) -> Map<String, MessageFolder>,
    private val today: () -> LocalDate,
    zone: () -> TimeZone = { TimeZone.currentSystemDefault() },
) : DevicePageSource(source, MailScope.Upcoming, zone) {
    override suspend fun load(
        query: MailQuery,
        cached: Boolean,
    ): InboxSnapshot {
        dates.load()
        val day = today()
        val found = rowsOf(dates.withDateFrom(day), cached)
        if (!cached) dates.gone(found.gone)
        val counting =
            found.messages
                .map { it.location.accountId }
                .distinct()
                .associateWith { folders(it) }
        val rows =
            found.messages
                .mapNotNull { row -> row.dateOn(day, counting[row.location.accountId].orEmpty())?.let { it to row } }
                .sortedWith(SOONEST_FIRST)
                .map { (date, row) -> row.placedOn(date) }
                .filter { query.keeps(it) }
        return found.copy(messages = rows)
    }

    private fun MailMessage.dateOn(
        day: LocalDate,
        folders: Map<String, MessageFolder>,
    ): MailDate? = conversationDate(byMail(threadMailboxes), folders, day, dates::speaksFor, dates::dates)?.date
}

private fun MailMessage.placedOn(date: MailDate): MailMessage {
    val at = date.day.atTime(date.time ?: LocalTime(0, 0))
    return copy(placedBy = RowPlacement(at, upcoming = true, shows = date))
}

/** By day, on one day a date without a time first, then by time; equal ones as they arrived, newest first. */
private val SOONEST_FIRST =
    compareBy<Pair<MailDate, MailMessage>>({ it.first.day }, { it.first.time })
        .thenByDescending { it.second.lastReceived }
