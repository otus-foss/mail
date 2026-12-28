package com.otusfoss.mail.core.dates.data

import com.otusfoss.core.jmap.calendars.CalendarEvent
import com.otusfoss.mail.core.dates.domain.CalledOff
import com.otusfoss.mail.core.dates.domain.DateKind
import com.otusfoss.mail.core.dates.domain.DateSource
import com.otusfoss.mail.core.dates.domain.FoundDates
import com.otusfoss.mail.core.dates.domain.MailDate
import com.otusfoss.mail.core.dates.domain.with
import com.otusfoss.mail.testing.fileEvent
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.UtcOffset
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

private val NOTHING = FoundDates()

private val concertBooking =
    MailDate(
        DateKind.Event,
        LocalDate(2027, 3, 12),
        LocalTime(20, 0),
        title = "Nachtfalter",
        source = DateSource.Booking,
    )

private val ZURICH = TimeZone.of("Europe/Zurich")

class FileDatesTest {
    private fun read(
        vararg events: String,
        here: TimeZone = ZURICH,
    ) = fileDates(events.map { CalendarEvent(Json.parseToJsonElement(it).jsonObject) }, ARRIVED, here)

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
        listOf(""""method": "cancel", """, """"status": "cancelled", """).forEach { cancelled ->
            val off = read(fileEvent(more = cancelled))

            assertEquals(listOf(CalledOff("ics:t-1")), off.calledOff)
            assertEquals(emptyList(), FoundDates().with(off).dates)
        }
    }

    @Test
    fun aCancelledEventThatDoesNotReadStillCallsItsBookingOff() =
        assertEquals(
            FoundDates(calledOff = listOf(CalledOff("ics:t-1"))),
            read(fileEvent(zone = "Mars/Olympus", more = """"method": "cancel", """)),
        )

    @Test
    fun aCancellingFileBesideBookingDataOfTheSameEventGivesNothing() {
        val off = read(fileEvent(more = """"method": "cancel", """))

        assertEquals(FoundDates(), FoundDates(listOf(concertBooking)).with(off))
    }

    @Test
    fun anEventBeforeTheMailArrivedOrFarAheadGivesNone() {
        assertEquals(NOTHING, read(fileEvent(start = "2026-12-01T20:00:00")))
        assertEquals(NOTHING, read(fileEvent(start = "9999-12-31T23:00:00")))
    }

    /** The day, time and offset a `DTSTART` of [utc] gives a device in [zone]. */
    private fun inUtc(
        utc: String,
        zone: String,
        name: String = "Etc/UTC",
    ) = read(fileEvent(start = utc, zone = name), here = TimeZone.of(zone))
        .dates
        .single()
        .let { Triple(it.day.toString(), it.time.toString(), it.offset.toString()) }

    @Test
    fun aTimeInUtcIsReadOnTheDevicesClockOnEitherSideOfMidnight() {
        assertEquals(Triple("2027-03-12", "20:00", "+01:00"), inUtc("2027-03-12T19:00:00", "Europe/Zurich"))
        assertEquals(Triple("2027-03-13", "00:30", "+01:00"), inUtc("2027-03-12T23:30:00", "Europe/Zurich"))
        assertEquals(Triple("2027-03-11", "19:30", "-05:00"), inUtc("2027-03-12T00:30:00", "America/New_York"))
    }

    @Test
    fun everyNameOfUtcMeansUtc() {
        listOf("UTC", "Z", "Etc/UCT", "Universal", "Etc/Greenwich", "GMT0", "Etc/GMT+0", "Zulu").forEach { name ->
            assertEquals(
                Triple("2027-03-13", "00:30", "+01:00"),
                inUtc("2027-03-12T23:30:00", "Europe/Zurich", name),
                name,
            )
        }
    }

    @Test
    fun aTimeInUtcKeepsItsMomentAndLengthOnADayOfAClockChange() {
        // Zurich skips from 2:00 to 3:00 on 28 March 2027 and repeats that hour on 31 October.
        assertEquals(Triple("2027-03-28", "03:30", "+02:00"), inUtc("2027-03-28T01:30:00", "Europe/Zurich"))
        assertEquals(Triple("2027-10-31", "02:30", "+01:00"), inUtc("2027-10-31T01:30:00", "Europe/Zurich"))
        assertEquals(180, only(fileEvent(start = "2027-03-28T00:00:00", zone = "Etc/UTC")).minutes)
    }

    @Test
    fun aZonedTimeKeepsThePlacesClockOnAnyDevice() {
        val date = read(fileEvent(), here = TimeZone.of("Asia/Tokyo")).dates.single()

        assertEquals(LocalTime(20, 0) to UtcOffset(hours = 1), date.time to date.offset)
    }

    @Test
    fun bookingDataAtEightWithoutAnOffsetAndTheSameEventInUtcStayOneDate() {
        val booked = concertBooking.copy(offset = null)
        val file = read(fileEvent(start = "2027-03-12T19:00:00", zone = "Etc/UTC"))

        val date = FoundDates(listOf(booked)).with(file).dates.single()

        assertEquals(booked.copy(uid = "t-1"), date)
    }

    @Test
    fun aTentativeEventAndOneThatOnlyListsOccurrencesGiveNone() {
        val overrides = """"recurrenceOverrides": {"2027-03-19T20:00:00": {}}, """
        assertEquals(NOTHING, read(fileEvent(more = """"status": "tentative", """)))
        assertEquals(NOTHING, read(fileEvent(more = overrides)))
    }

    @Test
    fun someoneWithoutAnAddressIsAGuest() {
        val unnamed = """"g": {"name": "Ada", "participationStatus": "accepted"}"""
        assertEquals(NOTHING, read(fileEvent(more = guests(unnamed))))
        assertEquals(NOTHING, read(fileEvent(more = """"participants": {$unnamed}, """)))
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

    @Test
    fun aLengthIsRealTimeOverTheHourThatComesTwice() {
        fun lasts(
            start: String,
            duration: String,
        ) = only(fileEvent(start = start, duration = duration)).minutes

        // Zurich passes 2:00 to 3:00 twice on 31 October 2027, and the first pass is meant.
        assertEquals(90, lasts("2027-10-31T02:15:00", "PT1H30M"))
        assertEquals(120, lasts("2027-10-31T01:30:00", "PT2H"))
    }
}
