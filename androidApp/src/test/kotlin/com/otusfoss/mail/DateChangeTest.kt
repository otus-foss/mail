package com.otusfoss.mail

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToIndex
import com.otusfoss.mail.core.dates.domain.DateKind
import com.otusfoss.mail.core.dates.domain.DateSource
import com.otusfoss.mail.core.dates.domain.MailDate
import com.otusfoss.mail.core.dates.presentation.MailDates
import com.otusfoss.mail.core.messages.domain.MailMessage
import com.otusfoss.mail.core.remoteimages.domain.MessageKey
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime
import kotlinx.datetime.UtcOffset
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class DateChangeTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()
    private val bill = DateScene.bill
    private val ticket = DateScene.ticket
    private val train =
        MailDate(
            DateKind.Event,
            LocalDate(2027, 2, 23),
            LocalTime(18, 23),
            UtcOffset(hours = 1),
            source = DateSource.Booking,
        )

    private val tap =
        SemanticsMatcher("shows the date") { it.config.getOrNull(SemanticsActions.OnClick)?.label == "Show the date" }
    private val sheet = hasText("Change date") and hasClickAction()
    private val go = hasText("Go") and hasClickAction()

    private fun shows(text: String) = compose.waitForNode(hasText(text, substring = true))

    private fun open(
        dates: MailDates,
        message: MailMessage,
        today: () -> LocalDate = { DateScene.today },
    ) {
        compose.showDated(message, dateContext(listOf(message), dates, today))
        compose.waitForNode(tap)
        compose.onNode(tap).performClick()
        compose.waitForNode(sheet)
    }

    private fun click(matcher: SemanticsMatcher) {
        compose.waitForNode(matcher)
        compose.onNode(matcher).performClick()
        compose.waitForIdle()
    }

    /** Turns the day wheel to its [index]th entry. The first one stands for no day. */
    private fun turnDayTo(index: Int) {
        compose.onNodeWithContentDescription("Day choices").performScrollToIndex(index)
        compose.waitForIdle()
    }

    private fun kept(
        dates: MailDates,
        emailId: String,
    ) = dates[MessageKey("acc", emailId)]

    @Test
    fun aNewDayOfATrainKeepsItsOddMinuteAndItsZone() {
        val dates = mailDates("ticket" to train)
        open(dates, ticket)

        click(sheet)
        // February offers each of its days, so the 25th is at 25.
        turnDayTo(25)
        click(go)
        compose.onNodeWithText("Choose time").assertExists()
        compose.screenshot("read/date_change_time")
        click(go)

        val moved = train.copy(day = LocalDate(2027, 2, 25), found = train.day)
        assertEquals(listOf(moved), kept(dates, "ticket"))
        shows("Thu 25 Feb, 18:23")
        compose.waitForNoNode(sheet)
    }

    @Test
    fun aDateWithoutATimeIsNotAskedForOne() {
        val dates = mailDates("bill" to DateScene.due)
        open(dates, bill)

        click(sheet)
        compose.screenshot("read/date_change_day")
        // January offers the days from today, the 24th, so the 30th is at 7.
        turnDayTo(7)
        click(go)

        val moved = DateScene.due.copy(day = LocalDate(2027, 1, 30), found = DateScene.friday)
        assertEquals(listOf(moved), kept(dates, "bill"))
        shows("Due Sat 30 Jan")
        compose.waitForNoNode(sheet)
        compose.onNodeWithText("Choose time").assertDoesNotExist()

        compose.onNode(tap).performClick()
        shows("“Zahlbar bis 29. Januar 2027”")
    }

    @Test
    fun midnightUnderTheDayPickerKeepsTheChosenDay() {
        val dates = mailDates("bill" to DateScene.due)
        var today by mutableStateOf(DateScene.today)
        open(dates, bill) { today }

        click(sheet)
        // The 30th, seven entries down while the wheel starts on the 24th.
        turnDayTo(7)
        // The 24th leaves the wheel, so every day moves up by one.
        compose.runOnUiThread { today = LocalDate(2027, 1, 25) }
        compose.waitForIdle()
        click(go)

        assertEquals(listOf(LocalDate(2027, 1, 30)), kept(dates, "bill").orEmpty().map { it.day })
    }

    @Test
    fun closingAPickerGoesBackToTheSheetAndChangesNothing() {
        val dates = mailDates("ticket" to train)
        open(dates, ticket)

        click(sheet)
        click(hasContentDescription("Close date chooser"))
        compose.onNode(sheet).assertExists()

        click(sheet)
        turnDayTo(25)
        click(go)
        click(hasContentDescription("Close time chooser"))

        compose.onNode(sheet).assertExists()
        compose.onNodeWithText("Choose time").assertDoesNotExist()
        assertEquals(listOf(train), kept(dates, "ticket"))
    }

    @Test
    fun aPickedDayThatIsPastByTheTimeStepGoesBackToTheDays() {
        var today by mutableStateOf(DateScene.today)
        val dates = mailDates("ticket" to train)
        open(dates, ticket) { today }
        click(sheet)
        turnDayTo(20)
        click(go)
        compose.onNodeWithText("Choose time").assertExists()

        today = LocalDate(2027, 2, 21)
        compose.waitForIdle()

        compose.onNodeWithText("Choose time").assertDoesNotExist()
        compose.onNodeWithContentDescription("Day choices").assertExists()
        assertEquals(listOf(train), kept(dates, "ticket"))
    }

    @Test
    fun confirmingTheSameDateDecidesNothing() {
        val dates = mailDates("bill" to DateScene.due)
        open(dates, bill)

        click(sheet)
        click(go)
        compose.waitForNoNode(sheet)

        // A decision would keep the old date whatever is read later.
        compose.runOnUiThread { dates.keep("bill", DateScene.extended) }
        shows("Due Fri 12 Feb")
    }

    @Test
    fun confirmingATimeWithSecondsKeepsThem() {
        val exact = train.copy(time = LocalTime(18, 23, 15))
        val dates = mailDates("ticket" to exact)
        open(dates, ticket)

        click(sheet)
        click(go)
        click(go)
        compose.waitForNoNode(sheet)

        assertEquals(listOf(exact), kept(dates, "ticket"))
    }

    @Test
    fun aDateFurtherThanFiveYearsAheadCanStillBePickedAgain() {
        val far = DateScene.due.copy(day = LocalDate(2034, 1, 27))
        val dates = mailDates("bill" to far)
        open(dates, bill)

        click(sheet)
        click(go)

        // A picker that ended sooner would have moved the date to its last day.
        assertEquals(listOf(far), kept(dates, "bill"))
    }

    @Test
    fun aPickerClosesWithItsSheetOnceTheDateIsGone() {
        val dates = mailDates("bill" to DateScene.due)
        open(dates, bill)
        click(sheet)

        compose.runOnUiThread { dates.keep("bill") }

        compose.waitForNoNode(go)
        compose.waitForNoNode(sheet)
        assertEquals(emptyList<MailDate>(), kept(dates, "bill"))
    }
}
