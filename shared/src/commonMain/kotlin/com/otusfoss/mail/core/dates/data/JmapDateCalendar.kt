package com.otusfoss.mail.core.dates.data

import com.otusfoss.core.jmap.GetMethod
import com.otusfoss.core.jmap.GetResult
import com.otusfoss.core.jmap.JmapCall
import com.otusfoss.core.jmap.JmapConnections
import com.otusfoss.core.jmap.JmapFilter
import com.otusfoss.core.jmap.SetMethod
import com.otusfoss.core.jmap.anyOf
import com.otusfoss.core.jmap.calendars.Calendar
import com.otusfoss.core.jmap.calendars.CalendarEvent
import com.otusfoss.core.jmap.calendars.CalendarType
import com.otusfoss.core.jmap.jmapCallOr
import com.otusfoss.mail.core.calendars.data.asChoice
import com.otusfoss.mail.core.calendars.data.calendarAccount
import com.otusfoss.mail.core.calendars.data.events
import com.otusfoss.mail.core.calendars.data.preferred
import com.otusfoss.mail.core.calendars.data.uidIs
import com.otusfoss.mail.core.calendars.data.writable
import com.otusfoss.mail.core.dates.domain.CalendarDate
import com.otusfoss.mail.core.dates.domain.CalendarEntry
import com.otusfoss.mail.core.dates.domain.DateCalendar
import com.otusfoss.mail.core.dates.domain.DateLookup
import com.otusfoss.mail.core.dates.domain.EventMove
import com.otusfoss.mail.core.dates.domain.EventState
import com.otusfoss.mail.core.dates.domain.MailDate
import com.otusfoss.mail.core.dates.domain.span
import com.otusfoss.mail.core.mail.MailAccount
import kotlinx.datetime.TimeZone

/** The events of mail dates, in the calendars of the mail account's login over JMAP Calendars. */
class JmapDateCalendar(
    private val connections: JmapConnections,
    private val zone: () -> TimeZone = { TimeZone.currentSystemDefault() },
) : DateCalendar {
    override suspend fun find(date: CalendarDate): DateLookup =
        jmapCallOr(DateLookup.Unreachable) {
            val account = connections.calendarAccount(date.mail.loginId) ?: return DateLookup.NoCalendars
            val found = account.lookUp(date)
            val writable = found.calendars.writable()
            val holding = found.event?.calendarIds.orEmpty()
            val chosen =
                writable.firstOrNull { it.id in holding } ?: writable.preferred() ?: return DateLookup.ReadOnly
            val choices = writable.map { it.asChoice() }
            DateLookup.Writable(choices, chosen.asChoice(), found.uid, found.event.stateAt(date.date))
        }

    override suspend fun save(
        date: CalendarDate,
        entry: CalendarEntry,
    ): String? =
        change(date, otherwise = null) { found ->
            val free = date.date.kind.isDeadline
            val saved = accepts(entry.saving(id, found.uid, found.event?.id, free))
            found.uid.takeIf { saved }
        }

    override suspend fun move(
        date: CalendarDate,
        from: MailDate,
    ): EventMove =
        change(date, otherwise = EventMove.Failed) { found ->
            val event = found.event
            val stored = event?.id ?: return@change EventMove.Gone
            val here = zone()
            val target = date.date.span(here)
            when {
                event.startsAs(target) -> EventMove.Moved
                !event.startsAs(from.span(here)) -> EventMove.Left
                accepts(moving(id, stored, target)) -> EventMove.Moved
                else -> EventMove.Failed
            }
        }

    override suspend fun remove(date: CalendarDate): Boolean =
        change(date, otherwise = false) { found ->
            val stored = found.event?.id ?: return@change true
            accepts(removing(id, stored))
        }

    /** [run] on what the server holds now for [date]; [otherwise] when that cannot be read or changed. */
    private suspend fun <T> change(
        date: CalendarDate,
        otherwise: T,
        run: suspend MailAccount.(Found) -> T,
    ): T =
        jmapCallOr(otherwise) {
            val account = connections.calendarAccount(date.mail.loginId) ?: return otherwise
            account.run(account.lookUp(date))
        }

    private suspend fun MailAccount.lookUp(date: CalendarDate): Found {
        val uids = date.uids(id)
        val known = listOfNotNull(date.uid, uids.ofDay, uids.ofBooking).distinct()
        lateinit var calendars: JmapCall<GetResult<Calendar>>
        lateinit var events: JmapCall<GetResult<CalendarEvent>>
        val response =
            connection.send {
                calendars = call(GetMethod(CalendarType, id))
                events = events(id, anyOf(known.map { JmapFilter.Condition(uidIs(it)) }))
            }
        val event = date.eventIn(response[events].list, uids, date.date.span(zone()))
        return Found(event?.uid ?: date.uid ?: date.newUid(id), response[calendars].list, event)
    }

    private fun CalendarEvent?.stateAt(date: MailDate): EventState =
        when {
            this == null -> EventState.Missing
            startsAs(date.span(zone())) -> EventState.AtDate
            else -> EventState.Elsewhere
        }

    private class Found(
        val uid: String,
        val calendars: List<Calendar>,
        val event: CalendarEvent?,
    )
}

private suspend fun MailAccount.accepts(change: SetMethod): Boolean = connection.call(change).firstError == null
