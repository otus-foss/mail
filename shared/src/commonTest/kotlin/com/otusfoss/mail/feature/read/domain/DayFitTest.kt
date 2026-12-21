package com.otusfoss.mail.feature.read.domain

import kotlinx.datetime.LocalDateTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class DayFitTest {
    private val lunch = event("Lunch", from = 12 to 30, to = 13 to 30)
    private val call = event("Call", from = 16 to 0, to = 17 to 0)
    private val time = time(14 to 0, 15 to 30)

    @Test
    fun theFirstOverlapCountsMost() {
        val review = event("Review", from = 15 to 0, to = 16 to 0)
        assertEquals(DayFit.Overlaps(review), dayFit(time, listOf(call, review, lunch)))
    }

    @Test
    fun anEventThatOnlyTouchesDoesNotOverlap() =
        assertEquals(DayFit.After(lunch, minutes = 0), dayFit(time(13 to 30, 14 to 0), listOf(lunch)))

    @Test
    fun theCloserNeighborIsNamed() {
        assertEquals(DayFit.After(lunch, minutes = 30), dayFit(time, listOf(lunch, call)))
        assertEquals(DayFit.Before(call, minutes = 15), dayFit(time(14 to 45, 15 to 45), listOf(lunch, call)))
        assertEquals(DayFit.Before(call, minutes = 30), dayFit(time, listOf(call)))
    }

    @Test
    fun freeEventsAndWholeDaysSayNothing() {
        assertNull(dayFit(time, listOf(lunch.copy(busy = false))))
        assertNull(dayFit(time.copy(allDay = true), listOf(lunch)))
    }

    private fun event(
        title: String,
        from: Pair<Int, Int>,
        to: Pair<Int, Int>,
    ) = DayEvent(title, place = null, time(from, to), color = null)

    private fun time(
        from: Pair<Int, Int>,
        to: Pair<Int, Int>,
    ) = EventTime(at(from), at(to))

    private fun at(time: Pair<Int, Int>) = LocalDateTime(2026, 10, 14, time.first, time.second)
}
