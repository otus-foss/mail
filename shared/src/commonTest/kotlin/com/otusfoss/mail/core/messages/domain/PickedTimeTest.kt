package com.otusfoss.mail.core.messages.domain

import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime
import kotlin.test.Test
import kotlin.test.assertEquals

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
}
