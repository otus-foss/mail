package com.otusfoss.mail.core.messages.presentation

import com.otusfoss.core.dateformat.DateFormatPreference
import com.otusfoss.core.dateformat.DateFormatter
import com.otusfoss.mail.core.messages.domain.ReceivedAt
import com.otusfoss.mail.core.settings.domain.DateStyle
import com.otusfoss.mail.core.settings.domain.MailListLayout
import com.otusfoss.mail.core.settings.presentation.label
import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals

class ReceivedLabelTest {
    private val formatter = DateFormatter(DateFormatPreference.DayMonthYearDots)

    // A Sunday.
    private val today = LocalDate(2026, 10, 11)

    private fun label(
        date: String,
        layout: MailListLayout = MailListLayout(),
    ) = formatter.listDateLabel(ReceivedAt(date, "16:15"), today, layout)

    @Test
    fun recentMailNamesTheTimeTheDayOrTheWeekday() {
        assertEquals("16:15", label("2026-10-11"))
        assertEquals("Yesterday", label("2026-10-10"))
        assertEquals("Mon", label("2026-10-05"))
    }

    @Test
    fun olderMailNamesTheDayAndTheYearOnlyWhenItIsNotThisYear() {
        assertEquals("4 Oct", label("2026-10-04"))
        assertEquals("1 Jan 2025", label("2025-01-01"))
    }

    @Test
    fun numberedDatesUseTheSavedDateFormat() {
        val numbers = MailListLayout(dateStyle = DateStyle.Relative, showThisYear = true)
        assertEquals("04.10.2026", label("2026-10-04", numbers))
        assertEquals("01.01.2025", label("2025-01-01", numbers))
    }

    @Test
    fun theFullStyleAlwaysNamesTheDateAndAddsTheTimeToday() {
        val full = MailListLayout(dateStyle = DateStyle.Full, showThisYear = true)
        assertEquals("11.10.2026 16:15", label("2026-10-11", full))
        assertEquals("10.10.2026", label("2026-10-10", full))
        assertEquals("05.10.2026", label("2026-10-05", full))
    }

    @Test
    fun monthNamesKeepRecentLabelsAndNameTheMonth() {
        val months = MailListLayout(dateStyle = DateStyle.RelativeMonths, showThisYear = true)
        assertEquals("Yesterday", label("2026-10-10", months))
        assertEquals("4 Oct 2026", label("2026-10-04", months))
        assertEquals("1 Jan 2025", label("2025-01-01", months))
        assertEquals("11 Oct 2026 16:15", label("2026-10-11", months.copy(dateStyle = DateStyle.FullMonths)))
    }

    @Test
    fun monthNamesFollowTheOrderOfTheDateFormat() {
        val monthFirst = DateFormatter(DateFormatPreference.MonthDayYearSlashes)
        val months = MailListLayout(dateStyle = DateStyle.RelativeMonths, showThisYear = true)
        assertEquals("Oct 4, 2026", monthFirst.listDateLabel(ReceivedAt("2026-10-04", "16:15"), today, months))
    }

    @Test
    fun withoutThisYearOnlyOlderDatesShowTheYear() {
        val noYear = MailListLayout(dateStyle = DateStyle.Relative, showThisYear = false)
        assertEquals("04.10", label("2026-10-04", noYear))
        assertEquals("01.01.2025", label("2025-01-01", noYear))
        assertEquals("4 Oct", label("2026-10-04", noYear.copy(dateStyle = DateStyle.RelativeMonths)))
        assertEquals("11.10 16:15", label("2026-10-11", noYear.copy(dateStyle = DateStyle.Full)))
    }

    @Test
    fun eachStyleExplainsItselfWithOneOlderDate() {
        assertEquals("Yesterday, then 20 Sep", formatter.dateStyleExample(MailListLayout(), today))
        assertEquals(
            "Always the date, like 20 Sep",
            formatter.dateStyleExample(MailListLayout(dateStyle = DateStyle.FullMonths), today),
        )
    }
}
