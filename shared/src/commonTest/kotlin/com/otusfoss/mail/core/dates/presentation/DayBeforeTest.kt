package com.otusfoss.mail.core.dates.presentation

import com.otusfoss.core.dateformat.DateFormatPreference
import com.otusfoss.core.dateformat.DateFormatter
import com.otusfoss.core.designsystem.shared.feedback.components.ToastState
import com.otusfoss.mail.core.dates.domain.DateKind
import com.otusfoss.mail.core.dates.domain.DateSource
import com.otusfoss.mail.core.dates.domain.MailDate
import com.otusfoss.mail.core.dates.domain.record
import com.otusfoss.mail.core.mailbox.MailboxRole
import com.otusfoss.mail.core.messages.domain.MailMessage
import com.otusfoss.mail.core.messages.domain.MessageFolder
import com.otusfoss.mail.core.messages.domain.ThreadMember
import com.otusfoss.mail.core.reminders.data.DeviceReminders
import com.otusfoss.mail.core.reminders.presentation.ReminderChoice
import com.otusfoss.mail.core.remoteimages.domain.MessageKey
import com.otusfoss.mail.testing.ADA_INBOX
import com.otusfoss.mail.testing.conversationOf
import com.otusfoss.mail.testing.mailMessage
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.time.Instant

/** Which mail the Remind me sheet offers the day before for, and which moment that is. */
class DayBeforeTest {
    private val today = LocalDate(2027, 3, 5)
    private val bill = row("m1")
    private val inbox =
        mapOf(ADA_INBOX.mailboxId to MessageFolder(ADA_INBOX.mailboxId, listOf("Inbox"), MailboxRole.Inbox))
    private val dates = MailDates()

    @Test
    fun everyDeadlineHasADayBefore() {
        listOf(DateKind.Due, DateKind.Renewal, DateKind.TrialEnd).forEachIndexed { at, kind ->
            keep("m$at", date(kind, 10))

            val offered = dayBefore(row("m$at"))

            assertEquals("The day before", offered?.label)
            assertEquals(LocalDateTime(2027, 3, 9, 8, 0), offered?.at)
        }
    }

    @Test
    fun aTicketHasNone() {
        keep("m1", date(DateKind.Event, 10))

        assertNull(dayBefore(bill))
    }

    @Test
    fun mailWithoutADateHasNone() {
        assertNull(dayBefore(bill))
    }

    @Test
    fun severalMailsHaveNone() {
        keep("m1", date(DateKind.Due, 10))
        keep("m2", date(DateKind.Due, 10))

        assertNull(dayBefore(bill, row("m2")))
        assertNull(dayBefore())
    }

    @Test
    fun aConversationOffersTheDayBeforeTheDateItsStripNames() {
        keep("m1", date(DateKind.Due, 10))
        val members = listOf("m2", "m1").map { ThreadMember(it, setOf(ADA_INBOX.mailboxId), ADA_INBOX.mailboxId) }

        val offered = dayBefore(row("m2").copy(conversation = conversationOf(members)))

        assertEquals(LocalDateTime(2027, 3, 9, 8, 0), offered?.at)
    }

    @Test
    fun aDateTheUserChangedMovesTheDayBefore() {
        keep("m1", date(DateKind.Due, 10))

        dates.change(MessageKey("ada", "m1"), date(DateKind.Due, 10), date(DateKind.Due, 20))

        assertEquals(LocalDateTime(2027, 3, 19, 8, 0), dayBefore(bill)?.at)
    }

    @Test
    fun aDateTodayGivesAMomentThatHasPassed() {
        keep("m1", date(DateKind.Due, 5))

        assertEquals(LocalDateTime(2027, 3, 4, 8, 0), dayBefore(bill)?.at)
    }

    @Test
    fun theDayBeforeStaysAtEightOverAChangeOfSummerTime() =
        runTest {
            // Zurich skips from 2:00 to 3:00 on Sunday 28 March 2027.
            keep("m1", date(DateKind.Due, 29))
            val at = LocalDateTime(2027, 3, 28, 8, 0)
            val reminders = DeviceReminders(store = null)
            val choice = zurich(reminders)

            assertEquals(at, dayBefore(bill)?.at)
            choice.remind(listOf(bill), at)

            val kept = reminders.load().values
            assertEquals(Instant.parse("2027-03-28T06:00:00Z"), kept.single().at)
            assertEquals(at, choice.chosen(listOf(bill), kept))
        }

    private fun TestScope.zurich(reminders: DeviceReminders) =
        ReminderChoice(
            reminders,
            this,
            ToastState(),
            { DateFormatter(DateFormatPreference.DayMonthYearDots) },
            { Instant.parse("2027-03-05T08:00:00Z") },
        ) { TimeZone.of("Europe/Zurich") }

    private fun dayBefore(vararg rows: MailMessage) = dates.dayBefore(rows.toList(), { inbox }, today)

    private fun keep(
        emailId: String,
        date: MailDate,
    ) = dates.add("ada", mapOf(emailId to record(1, date)))

    private fun date(
        kind: DateKind,
        day: Int,
    ) = MailDate(kind, LocalDate(2027, 3, day), source = DateSource.Booking)

    private fun row(id: String) =
        mailMessage(id, location = ADA_INBOX.copy(mailboxIds = setOf(ADA_INBOX.mailboxId)), emailId = id)
}
