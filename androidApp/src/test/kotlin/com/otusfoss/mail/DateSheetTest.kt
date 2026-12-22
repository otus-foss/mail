package com.otusfoss.mail

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.otusfoss.core.designsystem.theme.colors.ThemeBase
import com.otusfoss.mail.core.dates.domain.DateKind
import com.otusfoss.mail.core.dates.domain.DateSource
import com.otusfoss.mail.core.dates.domain.MailDate
import com.otusfoss.mail.core.dates.presentation.MailDates
import com.otusfoss.mail.core.messages.domain.MailMessage
import kotlinx.datetime.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class DateSheetTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()
    private val bill = DateScene.bill

    private val tap =
        SemanticsMatcher("shows the date") { it.config.getOrNull(SemanticsActions.OnClick)?.label == "Show the date" }

    private fun shows(text: String) = compose.waitForNode(hasText(text, substring = true))

    private fun open(
        dates: MailDates = mailDates("bill" to DateScene.due),
        message: MailMessage = bill,
        theme: ThemeBase = ThemeBase.Otus,
        fontScale: Float = 1f,
        today: () -> LocalDate = { DateScene.today },
    ) {
        val context = dateContext(listOf(message), dates, today)
        compose.showDated(message, context, palette(theme), fontScale)
        compose.waitForNode(tap)
        compose.onNode(tap).performClick()
        compose.waitForNode(closeButton)
    }

    private val closeButton = hasContentDescription("Close")

    private fun assertClosed() = compose.waitForNoNode(closeButton)

    private fun quoted(words: String) = compose.onNodeWithText("“$words”")

    private fun quoting(
        words: String,
        start: Int,
        end: Int,
    ) = MailDate(DateKind.Due, DateScene.friday, source = DateSource.Words(words, start, end))

    @Test
    fun theStripOpensWhereTheDateCameFrom() {
        open()
        quoted("Zahlbar bis 29. Januar 2027").assertIsDisplayed()
        compose.screenshot("read/date_sheet")

        compose.onNodeWithContentDescription("Close").performClick()
        assertClosed()
        shows("Due Fri 29 Jan")
    }

    @Test
    fun theSheetInLight() {
        open(theme = ThemeBase.Light)
        compose.screenshot("read/date_sheet_light")
    }

    @Test
    @Config(qualifiers = "w320dp-h480dp-mdpi")
    fun onASmallScreenAtTwiceTheTextSizeEveryRowIsReachedInReadingOrder() {
        val words =
            "Bitte überweisen Sie den offenen Betrag von CHF 84.60 ohne Abzug auf unser Konto, " +
                "zahlbar bis 29. Januar 2027"
        open(mailDates("bill" to DateScene.due(DateScene.friday, words)), fontScale = 2f)

        // The strip behind the sheet names the date too, so the sheet's title is its heading.
        val title = hasText("Due Fri 29 Jan") and SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading)
        val tops =
            listOf(title, hasText("“$words”"), hasText("Change date"), hasText("Remove date"))
                .map {
                    compose
                        .onNode(it)
                        .fetchSemanticsNode()
                        .positionInRoot.y
                }
        assertEquals(tops.sorted(), tops)
        compose.onNodeWithText("Remove date").performScrollTo().assertIsDisplayed()
        compose.screenshot("read/date_sheet_small_screen")
    }

    @Test
    fun aBookingSaysItIsFromTheBookingData() {
        open(mailDates("ticket" to DateScene.concert), DateScene.ticket, ThemeBase.Black)
        compose.onNodeWithText("From the booking data in this mail").assertIsDisplayed()
        compose.screenshot("read/date_sheet_booking_black")
    }

    @Test
    fun aLongQuoteWrapsInFullAtTwiceTheTextSize() {
        val words =
            "Bitte überweisen Sie den offenen Betrag von CHF 84.60 ohne Abzug auf unser Konto, " +
                "zahlbar bis 29. Januar 2027"
        open(mailDates("bill" to DateScene.due(DateScene.friday, words)), fontScale = 2f)
        quoted(words).assertIsDisplayed()
        compose.screenshot("read/date_sheet_large_text")
    }

    @Test
    fun aQuoteMayStartWithItsDateAndRunRightToLeft() {
        val words = "29. Januar 2027 ist der letzte Tag"
        val dates = mailDates("bill" to quoting(words, 0, 15))
        open(dates)
        quoted(words).assertIsDisplayed()

        val hebrew = "לתשלום עד 29.01.2027 בלבד"
        compose.runOnUiThread {
            dates.keep("bill", quoting(hebrew, 10, 20))
        }
        // The mail has another date now, so the sheet of the old one is gone.
        assertClosed()
        compose.onNode(tap).performClick()
        shows(hebrew)
        compose.screenshot("read/date_sheet_right_to_left")
    }

    @Test
    fun positionsOutsideTheWordsDoNotBreakTheSheet() {
        open(mailDates("bill" to quoting("bis Freitag", 40, -3)))
        quoted("bis Freitag").assertIsDisplayed()
    }

    @Test
    fun theSheetClosesOnceItsDayIsOver() {
        var today by mutableStateOf(DateScene.friday)
        open(today = { today })
        compose.runOnUiThread { today = LocalDate(2027, 1, 30) }
        assertClosed()
    }

    @Test
    fun theSheetClosesWhenTheMailNoLongerHasItsDate() {
        val dates = mailDates("bill" to DateScene.due)
        open(dates)
        compose.runOnUiThread { dates.keep("bill") }
        assertClosed()
    }

    /** The screen leaves and comes back with what it saved, as after the system recreates it. */
    @Test
    fun aRecreatedScreenKeepsTheStripAndNotTheSheet() {
        val context = dateContext(listOf(bill), mailDates("bill" to DateScene.due))
        var shown by mutableStateOf(true)
        compose.show {
            val saved = rememberSaveableStateHolder()
            if (shown) saved.SaveableStateProvider("read") { DatedScreen(bill, context) }
        }
        compose.waitForNode(tap)
        compose.onNode(tap).performClick()
        compose.waitForNode(closeButton)

        compose.runOnUiThread { shown = false }
        assertClosed()
        compose.runOnUiThread { shown = true }
        shows("Due Fri 29 Jan")
        compose.waitForIdle()

        assertClosed()
    }
}
