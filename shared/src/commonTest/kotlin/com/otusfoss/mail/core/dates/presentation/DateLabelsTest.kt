package com.otusfoss.mail.core.dates.presentation

import com.otusfoss.core.dateformat.DateFormatPreference
import com.otusfoss.core.dateformat.DateFormatter
import com.otusfoss.mail.core.dates.domain.DateKind
import com.otusfoss.mail.core.dates.domain.DateSource
import com.otusfoss.mail.core.dates.domain.MailDate
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime
import kotlin.test.Test
import kotlin.test.assertEquals

class DateLabelsTest {
    private val today = LocalDate(2027, 1, 24)
    private val dayFirst = DateFormatter(DateFormatPreference.DayMonthYearDots)
    private val monthFirst = DateFormatter(DateFormatPreference.MonthDayYearSlashes, "en-US")

    private fun date(
        kind: DateKind,
        day: LocalDate,
        time: LocalTime? = null,
    ) = MailDate(kind, day, time, source = DateSource.Booking)

    @Test
    fun eachKindIsNamedAndAnEventHasNoWord() {
        val titles =
            listOf(
                date(DateKind.Due, LocalDate(2027, 1, 29)),
                date(DateKind.Renewal, LocalDate(2027, 2, 3)),
                date(DateKind.TrialEnd, LocalDate(2027, 2, 1)),
                date(DateKind.Event, LocalDate(2027, 3, 26)),
            ).map { dayFirst.dateTitle(it, today) }

        assertEquals(listOf("Due Fri 29 Jan", "Renews Wed 3 Feb", "Trial ends Mon 1 Feb", "Fri 26 Mar"), titles)
    }

    @Test
    fun aTimeFollowsTheDayAsTheMailPrintsIt() {
        val evening = date(DateKind.Event, LocalDate(2027, 3, 12), LocalTime(20, 0))
        val morning = date(DateKind.Due, LocalDate(2027, 1, 29), LocalTime(8, 5))

        assertEquals("Fri 12 Mar, 20:00", dayFirst.dateTitle(evening, today))
        assertEquals("Fri Mar 12, 20:00", monthFirst.dateTitle(evening, today))
        assertEquals("Due Fri 29 Jan, 8:05", dayFirst.dateTitle(morning, today))
    }

    @Test
    fun aYearOtherThanThisOneIsNamed() {
        val later = date(DateKind.Renewal, LocalDate(2028, 1, 3))

        assertEquals("Renews Mon 3 Jan 2028", dayFirst.dateTitle(later, today))
        assertEquals("Renews Mon Jan 3, 2028", monthFirst.dateTitle(later, today))
    }

    @Test
    fun aRowsPillSaysTheDistanceThenTheDay() {
        val words = { kind: DateKind, day: Int -> dayFirst.pillWords(date(kind, LocalDate(2027, 1, day)), today) }

        assertEquals(
            listOf("Due today", "Due tomorrow", "Due 29 Jan"),
            listOf(24, 25, 29).map { words(DateKind.Due, it) },
        )
        assertEquals(
            listOf("Renews today", "Renews tomorrow", "Renews 29 Jan"),
            listOf(24, 25, 29).map { words(DateKind.Renewal, it) },
        )
        assertEquals(
            listOf("Trial ends today", "Trial ends tomorrow", "Trial ends 29 Jan"),
            listOf(24, 25, 29).map { words(DateKind.TrialEnd, it) },
        )
        assertEquals(listOf("Today", "Tomorrow", "29 Jan"), listOf(24, 25, 29).map { words(DateKind.Event, it) })
    }

    @Test
    fun aRowsPillWritesTheDayAsTheUserDoesWithAnotherYear() {
        val later = date(DateKind.Renewal, LocalDate(2028, 1, 3), LocalTime(8, 0))

        assertEquals("Renews 3 Jan 2028", dayFirst.pillWords(later, today))
        assertEquals("Renews Jan 3, 2028", monthFirst.pillWords(later, today))
        assertEquals("Jan 29", monthFirst.pillWords(date(DateKind.Event, LocalDate(2027, 1, 29)), today))
    }

    @Test
    fun aComingDayInAnotherYearNamesItFromSixMonthsAheadOn() {
        val december = LocalDate(2026, 12, 22)
        val words = { day: LocalDate -> dayFirst.pillWords(date(DateKind.Due, day), december) }

        assertEquals("Due 29 Jan", words(LocalDate(2027, 1, 29)))
        assertEquals("Due 21 Jun", words(LocalDate(2027, 6, 21)))
        assertEquals("Due 22 Jun 2027", words(LocalDate(2027, 6, 22)))
        assertEquals("Due 20 Dec 2027", words(LocalDate(2027, 12, 20)))
        assertEquals("Due Fri 29 Jan", dayFirst.dateTitle(date(DateKind.Due, LocalDate(2027, 1, 29)), december))
    }

    @Test
    fun aComingDayThisYearNeverNamesIt() =
        assertEquals("31 Dec", dayFirst.pillWords(date(DateKind.Event, LocalDate(2027, 12, 31)), today))

    @Test
    fun aDayGoneByNamesAnotherYear() =
        assertEquals("Thu 31 Dec 2026", dayFirst.dayLabel(LocalDate(2026, 12, 31), null, today))

    @Test
    fun theDistanceIsAlwaysCountedInDays() {
        assertEquals("Today", daysAway(today, today))
        assertEquals("Tomorrow", daysAway(LocalDate(2027, 1, 25), today))
        assertEquals("In 2 days", daysAway(LocalDate(2027, 1, 26), today))
        assertEquals("In 5 days", daysAway(LocalDate(2027, 1, 29), today))
        assertEquals("In 365 days", daysAway(LocalDate(2028, 1, 24), today))
    }

    @Test
    fun theCountCrossesAMonthsEndAndALeapDay() {
        assertEquals("Tomorrow", daysAway(LocalDate(2027, 2, 1), LocalDate(2027, 1, 31)))
        assertEquals("In 2 days", daysAway(LocalDate(2028, 3, 1), LocalDate(2028, 2, 28)))
        assertEquals("In 2 days", daysAway(LocalDate(2027, 3, 2), LocalDate(2027, 2, 28)))
        assertEquals("Tue 29 Feb 2028", dayFirst.dateTitle(date(DateKind.Event, LocalDate(2028, 2, 29)), today))
    }
}
