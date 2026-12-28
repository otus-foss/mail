package com.otusfoss.mail.core.messages.domain

import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime
import kotlinx.datetime.TimeZone
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Instant

class PickedTimeTest {
    @Test
    fun pickingStartsAtTheNextStepAheadAndCanMoveToTomorrow() {
        assertEquals(LocalDateTime(2026, 10, 17, 15, 0), earliestPick(LocalDateTime(2026, 10, 17, 14, 56)))
        assertEquals(LocalDateTime(2026, 10, 17, 15, 5), earliestPick(LocalDateTime(2026, 10, 17, 15, 0)))
        assertEquals(LocalDateTime(2026, 10, 18, 0, 0), earliestPick(LocalDateTime(2026, 10, 17, 23, 57)))
    }

    @Test
    fun todayStartsAtTheEarliestTimeAndTheLastDayEndsAtTheLimit() {
        val earliest = LocalDateTime(2026, 10, 17, 15, 0)
        val latest = LocalDateTime(2026, 10, 19, 9, 30)
        assertEquals(LocalTime(15, 0)..LocalTime(23, 59), pickableTimes(earliest.date, earliest, latest))
        assertEquals(LocalTime(0, 0)..LocalTime(23, 59), pickableTimes(LocalDate(2026, 10, 18), earliest, latest))
        assertEquals(LocalTime(0, 0)..LocalTime(9, 30), pickableTimes(latest.date, earliest, latest))
    }

    @Test
    fun theLastSecondBeforeMidnightDoesNotOfferThatMidnight() {
        assertEquals(LocalDateTime(2027, 1, 1, 0, 5), earliestPick(LocalDateTime(2026, 12, 31, 23, 59, 59)))
        assertEquals(LocalDateTime(2027, 1, 1, 0, 0), earliestPick(LocalDateTime(2026, 12, 31, 23, 59)))
    }

    @Test
    fun aTimeInTheRepeatedHourIsTheOneStillAhead() {
        val zurich = TimeZone.of("Europe/Zurich")
        val picked = LocalDateTime(2026, 10, 25, 2, 15)

        val before = Instant.parse("2026-10-24T12:00:00Z")
        assertEquals(Instant.parse("2026-10-25T00:15:00Z"), picked.instantAhead(before, zurich))
        val secondTime = Instant.parse("2026-10-25T01:10:00Z")
        assertEquals(Instant.parse("2026-10-25T01:15:00Z"), picked.instantAhead(secondTime, zurich))
    }
}
