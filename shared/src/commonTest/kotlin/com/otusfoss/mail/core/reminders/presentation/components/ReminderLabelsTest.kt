package com.otusfoss.mail.core.reminders.presentation.components

import com.otusfoss.core.dateformat.DateFormatPreference
import com.otusfoss.core.dateformat.DateFormatter
import kotlinx.datetime.LocalDateTime
import kotlin.test.Test
import kotlin.test.assertEquals

class ReminderLabelsTest {
    private val now = LocalDateTime(2026, 12, 31, 10, 30)
    private val monthFirst = DateFormatter(DateFormatPreference.MonthDayYearSlashes)
    private val dayFirst = DateFormatter(DateFormatPreference.DayMonthYearDots)

    @Test
    fun namesTodayAndTomorrowAndDatesOtherDays() {
        assertEquals("Reminds you today, 18:00", monthFirst.remindsLabel(LocalDateTime(2026, 12, 31, 18, 0), now))
        assertEquals("Reminds you tomorrow, 8:00", monthFirst.remindsLabel(LocalDateTime(2027, 1, 1, 8, 0), now))
        assertEquals("Reminds you on Mon Jan 4, 8:05", monthFirst.remindsLabel(LocalDateTime(2027, 1, 4, 8, 5), now))
        assertEquals("Reminds you on Mon 4 Jan, 8:05", dayFirst.remindsLabel(LocalDateTime(2027, 1, 4, 8, 5), now))
    }

    @Test
    fun namesTheYearOfAnotherOneFromSixMonthsAheadOn() {
        val within = LocalDateTime(2027, 6, 29, 8, 0)
        val half = LocalDateTime(2027, 6, 30, 8, 0)
        val far = LocalDateTime(2028, 12, 26, 8, 0)

        assertEquals("Reminds you on Tue Jun 29, 8:00", monthFirst.remindsLabel(within, now))
        assertEquals("Reminds you on Wed Jun 30, 2027, 8:00", monthFirst.remindsLabel(half, now))
        assertEquals("Reminds you on Tue Dec 26, 2028, 8:00", monthFirst.remindsLabel(far, now))
    }
}
