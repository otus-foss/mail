package com.otusfoss.mail.core.dates.domain

import com.otusfoss.core.jmap.JmapJson
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.UtcOffset
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

private val ZURICH = TimeZone.of("Europe/Zurich")
private val NEW_YORK = TimeZone.of("America/New_York")
private val WINTER = UtcOffset(hours = 1)
private val SUMMER = UtcOffset(hours = 2)
private val EVENING = LocalTime(20, 0)

class MovedDateTest {
    private val train =
        MailDate(
            DateKind.Event,
            LocalDate(2027, 2, 23),
            LocalTime(18, 23),
            WINTER,
            minutes = 45,
            title = "Birkental - Seewil",
            booking = "K7",
            source = DateSource.Booking,
        )

    private fun concert(
        day: LocalDate,
        offset: UtcOffset,
        time: LocalTime = EVENING,
    ) = MailDate(DateKind.Event, day, time, offset, source = DateSource.Booking)

    /** Where a calendar of [zone] puts this date. */
    private fun MailDate.startsIn(zone: TimeZone) = (span(zone) as DateSpan.Timed).start

    @Test
    fun anotherPlaceKeepsItsOffsetThroughAnotherDayAndTime() {
        val day = LocalDate(2027, 4, 2)
        val moved = train.movedTo(day, train.time, NEW_YORK)

        assertEquals(train.copy(day = day, found = train.day), moved)
        assertEquals(WINTER, train.movedTo(train.day, LocalTime(19, 0), NEW_YORK).offset)
    }

    @Test
    fun aDayPastTheSpringClockChangeKeepsTheHourTheUserSees() {
        val march = concert(LocalDate(2027, 3, 12), WINTER)

        val april = march.movedTo(LocalDate(2027, 4, 2), EVENING, ZURICH)

        assertNull(april.offset)
        assertEquals(LocalDateTime(2027, 4, 2, 20, 0), april.startsIn(ZURICH))
    }

    @Test
    fun aDayPastTheAutumnClockChangeKeepsTheHourTheUserSees() {
        val october = concert(LocalDate(2027, 10, 20), SUMMER)

        val november = october.movedTo(LocalDate(2027, 11, 5), EVENING, ZURICH)

        assertNull(november.offset)
        assertEquals(LocalDateTime(2027, 11, 5, 20, 0), november.startsIn(ZURICH))
    }

    @Test
    fun aDateChangedTwiceStaysALocalTime() {
        val march = concert(LocalDate(2027, 3, 12), WINTER)

        val twice =
            march
                .movedTo(LocalDate(2027, 4, 2), EVENING, ZURICH)
                .movedTo(LocalDate(2027, 4, 9), EVENING, ZURICH)

        assertNull(twice.offset)
        assertEquals(LocalDateTime(2027, 4, 9, 20, 0), twice.startsIn(ZURICH))
    }

    @Test
    fun aNewTimeOnTheSameDayKeepsTheOffset() {
        val moved = train.movedTo(train.day, LocalTime(19, 0), ZURICH)

        assertEquals(LocalTime(19, 0), moved.time)
        assertEquals(WINTER, moved.offset)
        assertNull(moved.found, "The mail names this day")
    }

    @Test
    fun aNewTimeOnTheOtherSideOfThatDaysClockChangeCountsAsLocal() {
        val night = concert(LocalDate(2027, 3, 28), WINTER, LocalTime(1, 0))

        val moved = night.movedTo(night.day, EVENING, ZURICH)

        assertNull(moved.offset)
        assertEquals(LocalDateTime(2027, 3, 28, 20, 0), moved.startsIn(ZURICH))
    }

    @Test
    fun theSecondPassOfARepeatedHourCountsAsTheDevicesOwn() {
        // New York passes 1:00 twice on 7 November 2027, the second time at -05:00.
        val night = concert(LocalDate(2027, 11, 7), UtcOffset(hours = -5), LocalTime(1, 0))

        val july = night.movedTo(LocalDate(2027, 7, 10), EVENING, NEW_YORK)

        assertNull(july.offset)
        assertEquals(LocalDateTime(2027, 7, 10, 20, 0), july.startsIn(NEW_YORK))
    }

    @Test
    fun theSecondPassOfARepeatedHalfHourCountsAsTheDevicesOwnToo() {
        // Lord Howe turns its clocks back half an hour, from 2:00 to 1:30, on 4 April 2027.
        val night = concert(LocalDate(2027, 4, 4), UtcOffset(hours = 10, minutes = 30), LocalTime(1, 45))

        val january = night.movedTo(LocalDate(2028, 1, 10), EVENING, TimeZone.of("Australia/Lord_Howe"))

        assertNull(january.offset)
    }

    @Test
    fun aNewTimeInTheSamePassOfARepeatedHourKeepsTheOffset() {
        val second = UtcOffset(hours = -5)
        val night = concert(LocalDate(2027, 11, 7), second, LocalTime(1, 0))

        assertEquals(second, night.movedTo(night.day, LocalTime(1, 30), NEW_YORK).offset)
    }

    @Test
    fun theDayTheMailNamesStaysThroughAnyNumberOfChanges() {
        val twice =
            train
                .movedTo(LocalDate(2027, 2, 25), train.time, ZURICH)
                .movedTo(LocalDate(2027, 3, 1), train.time, ZURICH)

        assertEquals(train.day, twice.found)
        assertNull(twice.movedTo(train.day, train.time, ZURICH).found, "Back on the mail's own day")
    }

    @Test
    fun theSameDayAndTimeChangeNothing() {
        assertEquals(train, train.movedTo(train.day, train.time, ZURICH))
    }

    @Test
    fun aDateSavedBeforeItHadTheMailsDayIsStillRead() {
        val saved = """{"kind":"Due","day":"2027-01-29","source":{"type":"booking"}}"""

        assertNull(JmapJson.decodeFromString(MailDate.serializer(), saved).found)
    }

    @Test
    fun aNewDayCancelledInTheSameMailGoes() =
        check(
            tuesday(
                "with its day",
                "Your new appointment is on 28 January 2027. Your appointment on 28 January 2027 has been cancelled.",
            ),
            tuesday(
                "named as new",
                "Your appointment was moved to 28 January 2027. The new appointment has since been cancelled.",
            ),
            tuesday(
                "the old one",
                "Your appointment was moved to 28 January 2027. The old appointment has been cancelled.",
                "Event 2027-01-28",
            ),
        )
}
