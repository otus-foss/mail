package com.otusfoss.mail

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotDisplayed
import androidx.compose.ui.test.assertTopPositionInRootIsEqualTo
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import com.otusfoss.core.designsystem.theme.colors.OtusPalette
import com.otusfoss.core.designsystem.theme.colors.ThemeBase
import com.otusfoss.mail.core.dates.domain.DateKind
import com.otusfoss.mail.core.dates.domain.DateSource
import com.otusfoss.mail.core.dates.domain.MailDate
import com.otusfoss.mail.core.dates.presentation.MailDates
import com.otusfoss.mail.feature.read.presentation.ReadContext
import kotlinx.datetime.LocalDate
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class DateStripTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()
    private val fixtures = ReadViewFixtures
    private val bill = DateScene.bill

    private fun showBill(
        dates: MailDates,
        context: ReadContext = dateContext(listOf(bill), dates),
        palette: OtusPalette = OtusPalette.Otus,
    ) = compose.showDated(bill, context, palette)

    private fun shows(text: String) = compose.waitForNode(hasText(text, substring = true))

    private fun absent(text: String) = compose.waitForNoNode(hasText(text, substring = true))

    @Test
    fun aDueDateShowsWithHowFarAwayItIs() {
        showBill(mailDates("bill" to DateScene.due))
        shows("Due Fri 29 Jan")
        compose.onNodeWithText("In 5 days").assertIsDisplayed()
        compose.screenshot("read/date_due")
    }

    @Test
    fun theStripInLight() {
        showBill(mailDates("bill" to DateScene.due), palette = palette(ThemeBase.Light))
        shows("Due Fri 29 Jan")
        compose.screenshot("read/date_due_light")
    }

    @Test
    fun theStripInBlack() {
        showBill(mailDates("bill" to DateScene.due), palette = palette(ThemeBase.Black))
        shows("Due Fri 29 Jan")
        compose.screenshot("read/date_due_black")
    }

    /** Frame 16's states that need no button: an event with a time, one without, and the day before. */
    @Test
    fun anEventShowsWithoutAWord() {
        val dates = mailDates("ticket" to DateScene.concert)
        var today by mutableStateOf(DateScene.today)
        compose.showDated(DateScene.ticket, dateContext(listOf(DateScene.ticket), dates, { today }))
        shows("Fri 12 Mar, 20:00")
        compose.onNodeWithText("In 47 days").assertIsDisplayed()
        compose.screenshot("read/date_event")

        compose.runOnUiThread { today = LocalDate(2027, 3, 11) }
        shows("Tomorrow")
        compose.screenshot("read/date_event_tomorrow")

        val allDay = MailDate(DateKind.Event, LocalDate(2027, 3, 26), source = DateSource.Booking)
        compose.runOnUiThread {
            today = DateScene.today
            dates.keep("ticket", allDay)
        }
        shows("In 61 days")
        compose.onNodeWithText("Fri 26 Mar").assertIsDisplayed()
        compose.screenshot("read/date_event_all_day")
    }

    @Test
    fun aConversationShowsTheNewestDateOverTheThreadStripOnEveryPage() {
        val dates = mailDates("extended" to DateScene.extended, "invoiced" to DateScene.due)
        val context = dateContext(DateScene.thread, dates)
        compose.showDated(DateScene.threadRow, context, actions = ScreenReminders().actions)
        shows("Due Fri 12 Feb")
        compose.onNodeWithText("In 19 days").assertIsDisplayed()
        val thread = latest().onFirst().getBoundsInRoot()
        val date = compose.onNodeWithText("Due Fri 12 Feb").getBoundsInRoot()
        assertTrue("The date at $date is above the thread strip at $thread", date.bottom < thread.top)
        compose.screenshot("read/date_conversation")

        compose.onRoot().performTouchInput { swipeLeft() }
        compose.waitForIdle()
        compose.onNodeWithText("Due Fri 12 Feb").assertIsDisplayed()
        latest().assertCountEquals(0)
    }

    /** The thread strip's own word for its newest mail, which it does not hand to screen readers. */
    private fun latest() = compose.onAllNodesWithText("Latest", useUnmergedTree = true)

    @Test
    fun theDateShowsBeforeTheConversationsPagesLoad() {
        val dates = mailDates("extended" to DateScene.extended)
        compose.showDated(DateScene.threadRow, dateContext(emptyList(), dates))
        shows("Due Fri 12 Feb")
    }

    @Test
    fun aDateTakesTheNewsletterStripsPlace() {
        val dates = mailDates(fixtures.digest.emailId to DateScene.due)
        compose.showDated(fixtures.digest, dateContext(listOf(fixtures.digest), dates))
        shows("Due Fri 29 Jan")
        absent("Mailing list")
    }

    @Test
    fun aDateTakesTheAlsoInStripsPlace() {
        val dates = mailDates(fixtures.invoice.emailId to DateScene.due)
        compose.showDated(fixtures.invoice, dateContext(listOf(fixtures.invoice), dates))
        shows("Due Fri 29 Jan")
        absent("Also in")
    }

    @Test
    fun theStripCountsDownAtMidnightAndGoesOnceTheDayIsOver() {
        var today by mutableStateOf(DateScene.today)
        val invoice = fixtures.invoice
        val dates = mailDates(invoice.emailId to DateScene.due)
        compose.showDated(invoice, dateContext(listOf(invoice), dates, { today }))
        shows("In 5 days")

        compose.runOnUiThread { today = LocalDate(2027, 1, 28) }
        shows("Tomorrow")
        compose.runOnUiThread { today = DateScene.friday }
        shows("Today")
        compose.runOnUiThread { today = LocalDate(2027, 1, 30) }
        absent("Due Fri 29 Jan")
        shows("Also in")
    }

    @Test
    fun aDateReadAfterTheBodyShowsWithoutMovingTheText() {
        val dates = mailDates()
        showBill(dates)
        shows("Betrag")
        absent("Due Fri")
        val body = compose.onNodeWithText("Betrag", substring = true).getBoundsInRoot()

        compose.runOnUiThread { dates.keep("bill", DateScene.due) }
        shows("Due Fri 29 Jan")
        compose.waitForIdle()

        compose.onNodeWithText("Betrag", substring = true).assertTopPositionInRootIsEqualTo(body.top)
    }

    @Test
    fun theStripGoesWhileTheSwitchIsOff() {
        var on by mutableStateOf(true)
        showBill(mailDates("bill" to DateScene.due, enabled = { on }))
        shows("Due Fri 29 Jan")

        compose.runOnUiThread { on = false }
        absent("Due Fri 29 Jan")
    }

    @Test
    fun zenModeHidesTheStrip() {
        var zen by mutableStateOf(false)
        val dates = mailDates("bill" to DateScene.due)
        showBill(dates, dateContext(listOf(bill), dates, zen = { zen }))
        shows("Due Fri 29 Jan")
        compose.runOnUiThread { zen = true }
        compose.waitForIdle()
        compose.onNodeWithText("Due Fri 29 Jan").assertIsNotDisplayed()
        compose.runOnUiThread { zen = false }
        compose.waitForIdle()
        compose.onNodeWithText("Due Fri 29 Jan").assertIsDisplayed()
    }
}
