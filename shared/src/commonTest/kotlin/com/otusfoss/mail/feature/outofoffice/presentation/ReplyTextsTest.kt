package com.otusfoss.mail.feature.outofoffice.presentation

import com.otusfoss.core.dateformat.DateFormatPreference
import com.otusfoss.core.dateformat.DateFormatter
import com.otusfoss.mail.feature.outofoffice.domain.OutOfOfficeReply
import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals

class ReplyTextsTest {
    private val dates = DateFormatter(DateFormatPreference.YearMonthDayDashes)
    private val today = LocalDate(2026, 10, 31)
    private val away =
        OutOfOfficeReply(enabled = true, firstDay = LocalDate(2026, 10, 30), lastDay = LocalDate(2026, 11, 13))
    private val open = OutOfOfficeReply(enabled = true)
    private val off = OutOfOfficeReply()

    @Test
    fun aReplySaysWhenItEndsOrStarts() {
        assertEquals("Until Nov 13", away.summary(dates, today))
        assertEquals("Until I turn it off", open.summary(dates, today))
        assertEquals("From Oct 30", away.summary(dates, LocalDate(2026, 10, 29)))
        assertEquals("Off", away.summary(dates, LocalDate(2026, 11, 14)))
        assertEquals("Off", off.summary(dates, today))
    }

    @Test
    fun theDatesRowNamesTheDays() {
        assertEquals("Oct 30 to Nov 13", away.days(dates))
        assertEquals("Nov 13", away.copy(firstDay = away.lastDay).days(dates))
        assertEquals("From Oct 30", away.copy(lastDay = null).days(dates))
        assertEquals("Until Nov 13", away.copy(firstDay = null).days(dates))
        assertEquals("Until I turn it off", off.days(dates))
    }

    @Test
    fun aStripNamesTheAccountOnlyAmongSeveral() {
        val companyA = ReplyAccount("a", "Company A", away)
        val studioB = ReplyAccount("b", "Studio B", open)

        fun texts(vararg accounts: ReplyAccount) = accounts.toList().stripTexts(dates, today).map { it.second }
        assertEquals(listOf("Out of office until Nov 13"), texts(companyA))
        assertEquals(listOf("Out of office"), texts(studioB))
        assertEquals(listOf("Company A until Nov 13", "Studio B until I turn it off"), texts(companyA, studioB))
    }
}
