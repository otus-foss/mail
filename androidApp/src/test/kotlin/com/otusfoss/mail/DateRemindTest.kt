package com.otusfoss.mail

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.text.TextLayoutResult
import com.otusfoss.mail.core.dates.domain.DateKind
import com.otusfoss.mail.core.dates.domain.DateSource
import com.otusfoss.mail.core.dates.domain.EventState
import com.otusfoss.mail.core.dates.domain.MailDate
import com.otusfoss.mail.core.dates.presentation.DateEvents
import com.otusfoss.mail.core.dates.presentation.MailDates
import com.otusfoss.mail.core.messages.domain.MailMessage
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** A deadline's line with Remind me, and what it says once a time waits, frames 4, 6, and 10 of the designs. */
@RunWith(RobolectricTestRunner::class)
class DateRemindTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()
    private val reminding = ScreenReminders()
    private val dates = mailDates("bill" to DateScene.due)
    private val dayBefore = LocalDateTime(2027, 1, 28, 8, 0)

    /** A time in a few days and one late in the year. */
    private val lines =
        listOf(
            dayBefore to REMINDS,
            LocalDateTime(2027, 12, 1, 8, 0) to "Reminds you Wed 1 Dec, 8:00",
        )

    /** About the longest detail there is without a year. */
    private val longest = LocalDateTime(2027, 9, 29, 23, 55) to "Reminds you Wed 29 Sep, 23:55"

    /** About the longest there is at all: a time over a year away names its year. */
    private val withYear = LocalDateTime(2028, 1, 26, 23, 55) to "Reminds you Wed 26 Jan 2028, 23:55"

    private val renewal = date(DateKind.Renewal, LocalDate(2027, 2, 3))
    private val trial = date(DateKind.TrialEnd, LocalDate(2027, 2, 1))
    private val deadlines =
        listOf(
            Triple(DateScene.due, "Due Fri 29 Jan", "In 5 days"),
            Triple(renewal, "Renews Wed 3 Feb", "In 10 days"),
            Triple(trial, "Trial ends Mon 1 Feb", "In 8 days"),
        )

    @Test
    fun everyDeadlineOffersRemindMe() {
        show()
        deadlines.forEach { (date, title, away) ->
            keep(date)
            shows(title)
            shows(away)
            shows(REMIND)
            absent(CHANGE)
        }
    }

    @Test
    fun aWaitingReminderIsNamedInPlaceOfTheCountdownAndTheButtonChangesIt() {
        show()
        compose.runOnUiThread { reminding.waits = dayBefore }
        deadlines.forEach { (date, title, away) ->
            keep(date)
            shows(title)
            shows(REMINDS)
            shows(CHANGE)
            absent(away)
            absent(REMIND)
        }
    }

    @Test
    fun theLineGoesBackOnceNoReminderWaits() {
        show()
        compose.runOnUiThread { reminding.waits = dayBefore }
        shows(REMINDS)

        compose.runOnUiThread { reminding.waits = null }

        shows("In 5 days")
        shows(REMIND)
        absent(REMINDS)
        absent(CHANGE)
    }

    @Test
    fun aReminderNamesAnotherYearSixMonthsAhead() {
        show()
        compose.runOnUiThread { reminding.waits = LocalDateTime(2027, 12, 31, 8, 0) }
        shows("Reminds you Fri 31 Dec, 8:00")
        compose.runOnUiThread { reminding.waits = LocalDateTime(2028, 1, 1, 8, 0) }
        shows("Reminds you Sat 1 Jan 2028, 8:00")
    }

    @Test
    fun aTicketHasNoRemindMeAndSaysNothingOfAReminder() {
        compose.runOnUiThread { reminding.waits = dayBefore }
        show(DateScene.ticket, mailDates("ticket" to DateScene.concert))

        shows("In 47 days")
        absent(REMIND)
        absent(CHANGE)
        absent(REMINDS)
    }

    @Test
    fun aDeadlineInTheCalendarKeepsRemindMeAndSaysSoUntilAReminderWaits() {
        val calendar = ScreenCalendar().apply { event = EventState.AtDate }
        show(events = DateEvents(dates, calendar))
        shows("In your calendar")
        shows(REMIND)

        compose.runOnUiThread { reminding.waits = dayBefore }

        shows(REMINDS)
        shows(CHANGE)
        absent("In your calendar")
    }

    @Test
    fun thereIsNoButtonWhereTheMenuOffersNoRemindMe() {
        val refused = ScreenReminders(offered = false)
        show(reminders = refused)

        shows("In 5 days")
        absent(REMIND)
    }

    @Test
    fun bothButtonsAskForTheConversationOfTheRow() {
        val thread = mailDates("invoiced" to DateScene.due)
        show(DateScene.threadRow, thread, pages = DateScene.thread)
        tap(REMIND)
        compose.runOnUiThread { reminding.waits = dayBefore }
        shows(CHANGE)
        compose.passDoubleTap()
        tap(CHANGE)

        assertEquals(listOf("extended", "extended"), reminding.asked)
    }

    @Test
    @Config(qualifiers = "w360dp-h800dp-xxhdpi")
    fun theLineKeepsItsSizeAsItsDetailAndButtonChange() {
        show()
        shows("In 5 days")
        val title = bounds("Due Fri 29 Jan")
        val button = bounds(REMIND)

        (lines + longest).forEach { (at, line) ->
            compose.runOnUiThread { reminding.waits = at }
            whole(line)

            assertEquals(line, title, bounds("Due Fri 29 Jan"))
            val change = bounds(CHANGE)
            val end = listOf(button.top, button.right, button.bottom)
            assertEquals(line, end, listOf(change.top, change.right, change.bottom))
        }
    }

    @Test
    @Config(qualifiers = "w360dp-h800dp-xxhdpi")
    fun nothingOfTheLineIsCutOn360dp() = nothingIsCut()

    @Test
    @Config(qualifiers = "w320dp-h640dp-xhdpi")
    fun nothingOfTheLineIsCutOn320dp() = nothingIsCut()

    @Test
    fun nothingOfTheLineIsCutInLargeText() = nothingIsCut(fontScale = 2f)

    @Test
    @Config(qualifiers = "w360dp-h800dp-xxhdpi")
    fun nothingOfTheLineIsCutInLargeTextOn360dp() = nothingIsCut(fontScale = 2f)

    @Test
    @Config(qualifiers = "w320dp-h640dp-xhdpi")
    fun nothingOfTheLineIsCutInLargeTextOn320dp() = nothingIsCut(fontScale = 2f)

    private fun nothingIsCut(fontScale: Float = 1f) {
        show(fontScale = fontScale)
        whole("In 5 days")
        (lines + longest + withYear).forEach { (at, line) ->
            compose.runOnUiThread { reminding.waits = at }
            listOf("Due Fri 29 Jan", line).forEach(::whole)
        }
    }

    /** Waits for [text] and checks that none of it is cut off. */
    private fun whole(text: String) {
        shows(text)
        compose.waitForIdle()
        val layouts = mutableListOf<TextLayoutResult>()
        compose
            .onNodeWithText(text, useUnmergedTree = true)
            .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
        assertFalse(text, layouts.single().hasVisualOverflow)
    }

    private fun show(
        message: MailMessage = DateScene.bill,
        dates: MailDates = this.dates,
        events: DateEvents = DateEvents(dates),
        reminders: ScreenReminders = reminding,
        pages: List<MailMessage> = listOf(message),
        fontScale: Float = 1f,
    ) = compose.showDated(
        message,
        dateContext(pages, dates, events = events),
        fontScale = fontScale,
        actions = reminders.actions,
    )

    private fun keep(date: MailDate) = compose.runOnUiThread { dates.keep("bill", date) }

    private fun date(
        kind: DateKind,
        day: LocalDate,
    ) = MailDate(kind, day, source = DateSource.Booking)

    private fun shows(text: String) = compose.waitForNode(hasText(text))

    private fun absent(text: String) = compose.waitForNoNode(hasText(text))

    private fun tap(text: String) {
        compose.waitForShown(text).performClick()
        compose.waitForIdle()
    }

    /** The bounds of what takes a tap on [text]: the whole line for its title, the button for its label. */
    private fun bounds(text: String) = compose.onNodeWithText(text).getBoundsInRoot()

    private companion object {
        const val REMIND = "Remind me"
        const val CHANGE = "Change"
        const val REMINDS = "Reminds you Thu 28 Jan, 8:00"
    }
}
