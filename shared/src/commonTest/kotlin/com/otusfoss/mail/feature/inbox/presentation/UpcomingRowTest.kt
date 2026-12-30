package com.otusfoss.mail.feature.inbox.presentation

import com.otusfoss.core.dateformat.DateFormatPreference
import com.otusfoss.core.dateformat.DateFormatter
import com.otusfoss.mail.core.dates.domain.DateKind
import com.otusfoss.mail.core.dates.domain.DateSource
import com.otusfoss.mail.core.dates.domain.MailDate
import com.otusfoss.mail.core.mailbox.MailboxRole
import com.otusfoss.mail.core.messages.domain.MailAttributes
import com.otusfoss.mail.core.messages.domain.MailLocation
import com.otusfoss.mail.core.messages.domain.MailMessage
import com.otusfoss.mail.core.messages.domain.MailSender
import com.otusfoss.mail.core.messages.domain.ReceivedAt
import com.otusfoss.mail.core.messages.domain.RowPlacement
import kotlinx.datetime.LocalDate
import kotlinx.datetime.atTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** How a row of the Upcoming page names its date. */
class UpcomingRowTest {
    private val due = MailDate(DateKind.Due, LocalDate(2027, 3, 11), source = DateSource.Booking)
    private val row =
        MailMessage(
            "m1",
            MailSender("Wasserwerk", "rechnung@example.ch"),
            "Rechnung",
            "",
            ReceivedAt("2027-01-05", "11:00"),
            MailLocation("Inbox", "ada", mailboxRole = MailboxRole.Inbox),
            attributes = MailAttributes(unread = false),
            placedBy = RowPlacement(due.day.atTime(0, 0), upcoming = true, shows = due),
        )

    private fun model(today: LocalDate) =
        conversationRow(
            row,
            RowLook(),
            DateFormatter(DateFormatPreference.DayMonthYearDots),
            today,
            mixed = false,
        )

    @Test
    fun theWordsOfTheDateStandWhereTheArrivalDateDoes() {
        val model = model(LocalDate(2027, 3, 10))

        assertEquals("Due tomorrow", model.text.trailing)
        assertEquals(true, model.text.trailingLeads)
        assertEquals(true, model.read)
        assertNull(model.dates, "No pill beside the words")
        assertEquals(
            1,
            model.text.description
                .split("Due tomorrow")
                .size - 1,
        )
    }

    @Test
    fun theWordsFollowTheDay() {
        assertEquals("Due today", model(LocalDate(2027, 3, 11)).text.trailing)
        assertEquals("Due 11 Mar", model(LocalDate(2027, 3, 12)).text.trailing)
    }
}
