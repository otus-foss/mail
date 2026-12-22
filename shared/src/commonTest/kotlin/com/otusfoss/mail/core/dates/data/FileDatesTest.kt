package com.otusfoss.mail.core.dates.data

import com.otusfoss.core.jmap.calendars.CalendarEvent
import com.otusfoss.mail.core.dates.domain.CalledOff
import com.otusfoss.mail.core.dates.domain.DateKind
import com.otusfoss.mail.core.dates.domain.DateSource
import com.otusfoss.mail.core.dates.domain.FoundDates
import com.otusfoss.mail.core.dates.domain.MailDate
import com.otusfoss.mail.testing.fileEvent
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime
import kotlinx.datetime.UtcOffset
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

private val NOTHING = FoundDates()

class FileDatesTest {
    private fun read(vararg events: String) =
        fileDates(events.map { CalendarEvent(Json.parseToJsonElement(it).jsonObject) }, ARRIVED)

    private fun only(vararg events: String) = read(*events).dates.single()

    private fun guests(vararg people: String) =
        """"organizerCalendarAddress": "mailto:shop@example.ch", "participants": {${people.joinToString()}}, """

    @Test
    fun anEventToKeepGivesItsDayTimeLengthAndPlace() =
        assertEquals(
            MailDate(
                kind = DateKind.Event,
                day = LocalDate(2027, 3, 12),
                time = LocalTime(20, 0),
                offset = UtcOffset(hours = 1),
                minutes = 180,
                title = "Nachtfalter",
                booking = "ics:t-1",
                source = DateSource.Booking,
                uid = "t-1",
            ),
            only(fileEvent()),
        )

    @Test
    fun aPublishedEventAndOneWithOnlyItsOrganizerAreKept() {
        assertEquals("t-1", only(fileEvent(more = """"method": "publish", """)).uid)
        val organizer = """"o": {"calendarAddress": "mailto:shop@example.ch", "roles": {"owner": true}}"""
        assertEquals("t-1", only(fileEvent(more = guests(organizer))).uid)
    }

    @Test
    fun wholeDaysHaveNoTimeAndAClockWithoutAZoneHasNoOffset() {
        val days = only(fileEvent(start = "2027-03-12T00:00:00", zone = null, duration = "P2D", allDay = true))
        assertEquals(Triple(null, null, 2 * 24 * 60), Triple(days.time, days.offset, days.minutes))

        val floating = only(fileEvent(zone = null))
        assertEquals(LocalTime(20, 0) to null, floating.time to floating.offset)
    }

    @Test
    fun anInvitationGivesNoDateWhateverItsAnswer() {
        val guest = """"g": {"calendarAddress": "mailto:ada@example.org", "participationStatus": "accepted"}"""
        assertEquals(NOTHING, read(fileEvent(more = guests(guest))))
        assertEquals(NOTHING, read(fileEvent(more = """"method": "request", """)))
    }

    @Test
    fun aRepeatingEventOneOccurrenceAndSeveralEventsGiveNone() {
        val weekly = """"recurrenceRule": {"frequency": "weekly"}, """
        val occurrence = """"recurrenceId": "2027-03-19T20:00:00", """
        assertEquals(NOTHING, read(fileEvent(more = weekly)))
        assertEquals(NOTHING, read(fileEvent(more = occurrence)))
        assertEquals(NOTHING, read(fileEvent(more = occurrence + """"status": "cancelled", """)))
        assertEquals(NOTHING, read(fileEvent(uid = "a"), fileEvent(uid = "b")))
        assertEquals(NOTHING, read())
    }

    @Test
    fun aCancelledEventCallsItsBookingOff() {
        val calledOff = FoundDates(calledOff = listOf(CalledOff("ics:t-1")))
        assertEquals(calledOff, read(fileEvent(more = """"method": "cancel", """)))
        assertEquals(calledOff, read(fileEvent(more = """"status": "cancelled", """)))
    }

    @Test
    fun anEventBeforeTheMailArrivedOrFarAheadGivesNone() {
        assertEquals(NOTHING, read(fileEvent(start = "2026-12-01T20:00:00")))
        assertEquals(NOTHING, read(fileEvent(start = "9999-12-31T23:00:00")))
    }

    @Test
    fun whatCannotBeReadGivesNothing() {
        assertEquals(NOTHING, read(fileEvent(zone = "Mars/Olympus")))
        assertEquals(NOTHING, read(fileEvent(start = "soon")))
        assertEquals(NOTHING, read(fileEvent(duration = "P99999999999D")))
        assertEquals(NOTHING, read(fileEvent(uid = "u".repeat(100_000))))
    }

    @Test
    fun aHugeTitleIsCutAndAnEndlessLengthIsLeftOut() {
        val title = "Gala ".repeat(20_000)
        assertEquals(200, only(fileEvent(title = title)).title?.length)
        assertNull(only(fileEvent(duration = "P4000D")).minutes)
        assertNull(only(fileEvent(duration = "P999999999D")).minutes)
    }

    @Test
    fun thousandsOfEventsGiveNone() {
        val many = Array(5_000) { fileEvent(uid = "e$it") }
        assertEquals(NOTHING, read(*many))
    }
}
