package com.otusfoss.mail.core.dates.data

import com.otusfoss.core.jmap.GetMethod
import com.otusfoss.core.jmap.GetResult
import com.otusfoss.core.jmap.JmapCall
import com.otusfoss.core.jmap.JmapConnections
import com.otusfoss.core.jmap.JmapException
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
import com.otusfoss.mail.core.dates.domain.EventRemoval
import com.otusfoss.mail.core.dates.domain.EventSave
import com.otusfoss.mail.core.dates.domain.EventState
import com.otusfoss.mail.core.dates.domain.MailDate
import com.otusfoss.mail.core.dates.domain.span
import com.otusfoss.mail.core.mail.MailAccount
import kotlinx.datetime.IllegalTimeZoneException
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
            val state = found.event.stateAt(date)
            val ours = found.event?.let { date.mayChange(it) } ?: true
            DateLookup.Writable(choices, chosen.asChoice(), found.uid, state, found.event?.timeZone, ours)
        }

    override suspend fun save(
        date: CalendarDate,
        entry: CalendarEntry,
    ): EventSave? =
        change(date, otherwise = null) { found ->
            // What the app may not change holds the date already and is not written over.
            if (found.event?.let { date.mayChange(it) } == false) return@change EventSave(found.uid, written = false)
            val free = date.date.kind.isDeadline
            val stored = found.event?.id
            val result = connection.call(entry.saving(id, found.uid, stored, free, found.state))
            EventSave(found.uid, eventId = stored ?: result.createdId(CREATION)).takeIf { result.firstError == null }
        }

    override suspend fun move(
        date: CalendarDate,
        from: MailDate,
    ): EventMove =
        change(date, otherwise = EventMove.Failed) { found ->
            val event = found.event
            val stored = event?.id ?: return@change EventMove.Gone
            val own = zoneOf(date)
            val target = date.date.span(own)
            when {
                event.startsAs(target) -> EventMove.Moved
                !date.mayChange(event) -> EventMove.Left
                !event.startsAs(from.span(own)) -> EventMove.Left
                accepts(moving(id, stored, target, found.state)) -> EventMove.Moved
                else -> EventMove.Failed
            }
        }

    override suspend fun remove(date: CalendarDate): EventRemoval =
        change(date, otherwise = EventRemoval.Failed) { found ->
            val event = found.event
            val stored = event?.id ?: return@change EventRemoval.Removed
            when {
                !date.mayChange(event) -> EventRemoval.Kept
                accepts(removing(id, stored, found.state)) -> EventRemoval.Removed
                else -> EventRemoval.Failed
            }
        }

    /**
     * [run] on what the server holds now for [date]; [otherwise] when that cannot be read or changed.
     * A change names the state it read, so one that another device overtook is looked at again.
     */
    private suspend fun <T> change(
        date: CalendarDate,
        otherwise: T,
        run: suspend MailAccount.(Found) -> T,
    ): T =
        jmapCallOr(otherwise) {
            val account = connections.calendarAccount(date.mail.loginId) ?: return otherwise
            try {
                account.run(account.lookUp(date))
            } catch (expected: JmapException.MethodError) {
                if (expected.type != "stateMismatch") throw expected
                account.run(account.lookUp(date))
            }
        }

    private suspend fun MailAccount.lookUp(date: CalendarDate): Found {
        val uids = date.uids(id)
        val known = listOfNotNull(date.uid, uids.ofFile, uids.ofDay, uids.ofBooking, uids.ofStart).distinct()
        lateinit var calendars: JmapCall<GetResult<Calendar>>
        lateinit var events: JmapCall<GetResult<CalendarEvent>>
        val response =
            connection.send {
                calendars = call(GetMethod(CalendarType, id))
                events = events(id, anyOf(known.map { JmapFilter.Condition(uidIs(it)) }))
            }
        val event = date.eventIn(response[events].list, uids, date.date.span(zoneOf(date)))
        val state = response[events].state
        return Found(event?.uid ?: date.uid ?: date.newUid(id), response[calendars].list, event, state)
    }

    private fun CalendarEvent?.stateAt(date: CalendarDate): EventState =
        when {
            this == null -> EventState.Missing
            startsAs(date.date.span(zoneOf(date))) -> EventState.AtDate
            else -> EventState.Elsewhere
        }

    /**
     * Whether [event] is the app's to change for this date. One under the file's uid is only once
     * this device added that very event, since the user may have imported the file themselves.
     */
    private fun CalendarDate.mayChange(event: CalendarEvent): Boolean {
        val added = written && (writtenAs.isEmpty() || event.id in writtenAs)
        return event.isOurs && (added || event.uid != date.uid)
    }

    /**
     * The zone [date]'s times are of: its saved event's, else this device's. An event in UTC names no
     * place, and its date reads on the device's clock.
     */
    private fun zoneOf(date: CalendarDate): TimeZone =
        date.zone?.takeUnless { it in UTC_ZONES }?.let(::zoneOrNull) ?: zone()

    private class Found(
        val uid: String,
        val calendars: List<Calendar>,
        val event: CalendarEvent?,
        /** The state the event was read at. */
        val state: String,
    )
}

private fun zoneOrNull(id: String): TimeZone? =
    try {
        TimeZone.of(id)
    } catch (expected: IllegalTimeZoneException) {
        null
    }

private suspend fun MailAccount.accepts(change: SetMethod): Boolean = connection.call(change).firstError == null
