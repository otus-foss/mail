package com.otusfoss.mail.feature.compose.presentation

import com.otusfoss.core.dateformat.DateFormatPreference
import com.otusfoss.core.dateformat.DateFormatter
import com.otusfoss.mail.core.messages.domain.ReplyWait
import com.otusfoss.mail.feature.compose.presentation.components.planLabel
import com.otusfoss.mail.feature.compose.presentation.components.replyWaitLabel
import kotlinx.datetime.LocalDateTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class DraftReminderTest {
    private var scheduledFor: LocalDateTime? = null
    private val now = LocalDateTime(2026, 10, 30, 14, 30)
    private val reminder = DraftReminder(chosen = null, { scheduledFor }, { now })

    @Test
    fun aReadyMadeWaitFollowsTheSchedule() {
        assertNull(reminder.remindAt)
        reminder.choose(ReplyWait.Days(7))
        assertEquals(LocalDateTime(2026, 11, 6, 8, 0), reminder.remindAt)
        scheduledFor = LocalDateTime(2026, 11, 2, 8, 0)
        assertEquals(LocalDateTime(2026, 11, 9, 8, 0), reminder.remindAt)
        reminder.choose(null)
        assertNull(reminder.remindAt)
    }

    @Test
    fun aScheduleThatPassesThePickedTimeWaitsThreeDays() {
        reminder.choose(ReplyWait.Until(LocalDateTime(2026, 11, 1, 9, 0)))
        scheduledFor = LocalDateTime(2026, 11, 2, 8, 0)
        assertEquals(ReplyWait.Days(3), reminder.wait)
        assertEquals(LocalDateTime(2026, 11, 5, 8, 0), reminder.remindAt)
    }

    @Test
    fun aScheduledTimeThatPassedCountsAsNow() {
        scheduledFor = LocalDateTime(2026, 10, 30, 8, 0)
        assertEquals(now, reminder.sentAt)
    }

    @Test
    fun labelsNameTheWeekdayWithinAWeekAndTheDateAfterIt() {
        val dates = DateFormatter(DateFormatPreference.DayMonthYearDots)
        assertEquals("Mon, 8:00", dates.replyWaitLabel(LocalDateTime(2026, 11, 2, 8, 0), now))
        assertEquals("Fri 6 Nov, 8:00", dates.replyWaitLabel(LocalDateTime(2026, 11, 6, 8, 0), now))
    }

    @Test
    fun theLineAboveTheBarNamesTheFilesAndTheDayOnceAReminderIsSet() {
        val dates = DateFormatter(DateFormatPreference.DayMonthYearDots)
        val friday = LocalDateTime(2026, 11, 6, 8, 0)
        assertEquals("Reminds Fri 6 Nov if no reply", dates.planLabel(files = null, friday))
        assertEquals("3 files, reminds Fri 6 Nov", dates.planLabel("3 files", friday))
        assertNull(dates.planLabel("3 files", remindAt = null))
    }
}
