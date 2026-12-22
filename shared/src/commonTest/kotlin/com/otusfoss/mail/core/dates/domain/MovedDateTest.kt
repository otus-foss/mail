package com.otusfoss.mail.core.dates.domain

import com.otusfoss.core.jmap.JmapJson
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime
import kotlinx.datetime.UtcOffset
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class MovedDateTest {
    private val train =
        MailDate(
            DateKind.Event,
            LocalDate(2027, 2, 23),
            LocalTime(18, 23),
            UtcOffset(hours = 1),
            minutes = 45,
            title = "Birkental - Seewil",
            booking = "K7",
            source = DateSource.Booking,
        )

    @Test
    fun anotherDayKeepsTheTimeAndItsZoneAndRemembersTheDayTheMailNames() {
        val moved = train.movedTo(LocalDate(2027, 2, 25), train.time)

        assertEquals(train.copy(day = LocalDate(2027, 2, 25), found = train.day), moved)
    }

    @Test
    fun anotherTimeDropsTheZone() {
        val moved = train.movedTo(train.day, LocalTime(19, 0))

        assertEquals(LocalTime(19, 0), moved.time)
        assertNull(moved.offset)
        assertNull(moved.found, "The mail names this day")
    }

    @Test
    fun theDayTheMailNamesStaysThroughAnyNumberOfChanges() {
        val twice = train.movedTo(LocalDate(2027, 2, 25), train.time).movedTo(LocalDate(2027, 3, 1), train.time)

        assertEquals(train.day, twice.found)
        assertNull(twice.movedTo(train.day, train.time).found, "Back on the mail's own day")
    }

    @Test
    fun theSameDayAndTimeChangeNothing() {
        assertEquals(train, train.movedTo(train.day, train.time))
    }

    @Test
    fun aDateSavedBeforeItHadTheMailsDayIsStillRead() {
        val saved = """{"kind":"Due","day":"2027-01-29","source":{"type":"booking"}}"""

        assertNull(JmapJson.decodeFromString(MailDate.serializer(), saved).found)
    }
}
