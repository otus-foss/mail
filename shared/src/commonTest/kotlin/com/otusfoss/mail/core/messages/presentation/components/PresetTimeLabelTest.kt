package com.otusfoss.mail.core.messages.presentation.components

import com.otusfoss.core.dateformat.DateFormatPreference
import com.otusfoss.core.dateformat.DateFormatter
import kotlinx.datetime.LocalDateTime
import kotlin.test.Test
import kotlin.test.assertEquals

/** The time of a ready-made row, which is also the time a row of the Reminders page shows. */
class PresetTimeLabelTest {
    private val now = LocalDateTime(2026, 12, 31, 10, 30)
    private val dates = DateFormatter(DateFormatPreference.DayMonthYearDots)

    @Test
    fun aDayWithinSixMonthsHasNoYearEvenInAnotherOne() {
        assertEquals("Thu 28 Jan, 8:00", dates.presetTimeLabel(LocalDateTime(2027, 1, 28, 8, 0), now))
        assertEquals("Tue 29 Jun, 8:00", dates.presetTimeLabel(LocalDateTime(2027, 6, 29, 8, 0), now))
    }

    @Test
    fun aDayInAnotherYearFromSixMonthsAheadOnNamesIt() {
        assertEquals("Wed 30 Jun 2027, 8:00", dates.presetTimeLabel(LocalDateTime(2027, 6, 30, 8, 0), now))
        assertEquals("Tue 26 Dec 2028, 8:00", dates.presetTimeLabel(LocalDateTime(2028, 12, 26, 8, 0), now))
    }
}
