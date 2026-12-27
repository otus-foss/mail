package com.otusfoss.mail.core.dates.domain

import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.UtcOffset
import kotlin.test.Test
import kotlin.test.assertEquals

class DateSpanTest {
    private val zurich = TimeZone.of("Europe/Zurich")
    private val friday = LocalDate(2027, 3, 12)
    private val concert = event(friday, LocalTime(20, 0))

    private fun event(
        day: LocalDate,
        time: LocalTime? = null,
        offset: UtcOffset? = null,
        minutes: Int? = null,
    ) = MailDate(DateKind.Event, day, time, offset, minutes, source = DateSource.Booking)

    private fun timed(
        start: LocalDateTime,
        minutes: Int,
        zone: TimeZone = zurich,
    ) = DateSpan.Timed(start, zone, minutes)

    @Test
    fun aTimeWithoutALengthLastsAnHour() {
        assertEquals(timed(LocalDateTime(2027, 3, 12, 20, 0), 60), concert.span(zurich))
    }

    @Test
    fun anEventKeepsItsLength() {
        assertEquals(timed(LocalDateTime(2027, 3, 12, 20, 0), 150), concert.copy(minutes = 150).span(zurich))
    }

    @Test
    fun aPlacesClockIsTurnedIntoTheDevices() {
        val flight = event(friday, LocalTime(20, 0), UtcOffset(hours = 1), minutes = 95)
        val london = TimeZone.of("Europe/London")
        assertEquals(timed(LocalDateTime(2027, 3, 12, 19, 0), 95, london), flight.span(london))
        // In Tokyo the same moment is on the next day.
        val tokyo = TimeZone.of("Asia/Tokyo")
        assertEquals(timed(LocalDateTime(2027, 3, 13, 4, 0), 95, tokyo), flight.span(tokyo))
    }

    @Test
    fun aClockWithoutAPlaceStaysWhatItSays() {
        val tokyo = TimeZone.of("Asia/Tokyo")
        assertEquals(timed(LocalDateTime(2027, 3, 12, 20, 0), 60, tokyo), concert.span(tokyo))
    }

    @Test
    fun aStayOverSeveralNightsEndsAtThePrintedClockAlsoOverAClockChange() {
        // Check-in on Friday at 15:00, out on Monday at 11:00; the clocks go back on Sunday.
        val stay = event(LocalDate(2027, 10, 29), LocalTime(15, 0), minutes = 68 * 60)
        assertEquals(timed(LocalDateTime(2027, 10, 29, 15, 0), 69 * 60), stay.span(zurich))
    }

    @Test
    fun aNightOverAClockChangeEndsAtThePrintedClock() {
        // From 01:30 for two printed hours, over the hour that is skipped.
        val night = event(LocalDate(2027, 3, 28), LocalTime(1, 30), minutes = 120)
        assertEquals(timed(LocalDateTime(2027, 3, 28, 1, 30), 60), night.span(zurich))
        // With the place's offset the two hours are real ones.
        val dated = night.copy(offset = UtcOffset(hours = 1))
        assertEquals(timed(LocalDateTime(2027, 3, 28, 1, 30), 120), dated.span(zurich))
    }

    @Test
    fun aTimeThatTheClocksSkipMovesOn() {
        val gap = event(LocalDate(2027, 3, 28), LocalTime(2, 30))
        assertEquals(LocalDateTime(2027, 3, 28, 3, 30), (gap.span(zurich) as DateSpan.Timed).start)
    }

    @Test
    fun aDateWithoutATimeTakesWholeDays() {
        assertEquals(DateSpan.Days(friday), event(friday).span(zurich))
        assertEquals(DateSpan.Days(friday, 4), event(friday, minutes = 4 * 24 * 60).span(zurich))
    }

    @Test
    fun aDeadlineTakesItsDayEvenWithATime() {
        DateKind.entries.filter { it.isDeadline }.forEach { kind ->
            val due = concert.copy(kind = kind, offset = UtcOffset(hours = 9))
            assertEquals(DateSpan.Days(friday), due.span(zurich), kind.name)
        }
    }

    @Test
    fun movingASpanKeepsItsLengthAndItsKind() {
        val later = LocalDate(2027, 3, 19)
        val span = concert.copy(minutes = 150).span(zurich)
        assertEquals(timed(LocalDateTime(2027, 3, 19, 20, 0), 150), span.movedTo(later, null))
        assertEquals(timed(LocalDateTime(2027, 3, 19, 21, 30), 150), span.movedTo(later, LocalTime(21, 30)))
        assertEquals(DateSpan.Days(later, 4), DateSpan.Days(friday, 4).movedTo(later, LocalTime(9, 0)))
    }

    @Test
    fun anAssumedHourStaysAnHourWhenTheClocksGoBack() {
        val night = event(LocalDate(2027, 10, 31), LocalTime(2, 30))
        assertEquals(60, (night.span(zurich) as DateSpan.Timed).minutes)
    }
}
