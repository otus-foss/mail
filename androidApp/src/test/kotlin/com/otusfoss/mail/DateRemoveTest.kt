package com.otusfoss.mail

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.otusfoss.core.designsystem.shared.feedback.components.ToastState
import com.otusfoss.mail.core.dates.domain.DateKind
import com.otusfoss.mail.core.dates.domain.DateSource
import com.otusfoss.mail.core.dates.domain.MailDate
import com.otusfoss.mail.core.dates.presentation.MailDates
import com.otusfoss.mail.core.remoteimages.domain.MessageKey
import kotlinx.datetime.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class DateRemoveTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()
    private val bill = DateScene.bill
    private val toasts = ToastState()
    private val tap =
        isShown() and
            SemanticsMatcher(
                "shows the date",
            ) { it.config.getOrNull(SemanticsActions.OnClick)?.label == "Show the date" }
    private val remove = hasText("Remove date") and hasClickAction()
    private val undo = hasText("Undo") and hasClickAction()

    private fun shows(text: String) = compose.waitForNode(hasText(text, substring = true))

    private fun absent(text: String) = compose.waitForNoNode(hasText(text, substring = true))

    private fun click(matcher: SemanticsMatcher) {
        compose.waitForNode(matcher)
        compose.onNode(matcher).performClick()
        compose.waitForIdle()
    }

    /**
     * Removes the date with the clock held, since an idle wait would run the toast's whole time
     * and it would be gone.
     */
    private fun removeDate() {
        click(tap)
        compose.waitForNode(remove)
        compose.mainClock.autoAdvance = false
        compose.onNode(remove).performClick()
        pass()
    }

    /** Lets the sheet, the line and the toast finish moving. */
    private fun pass() {
        compose.mainClock.advanceTimeBy(SETTLED_MILLIS)
        compose.waitForIdle()
    }

    private fun undo() {
        compose.onNode(undo).performClick()
        pass()
    }

    private fun kept(
        dates: MailDates,
        emailId: String,
    ) = dates[MessageKey("acc", emailId)]

    @Test
    fun removeTakesEveryDateOfTheMailAndUndoPutsThemBack() {
        val dates = mailDates()
        val back = MailDate(DateKind.Event, LocalDate(2027, 2, 27), source = DateSource.Booking)
        dates.keep("bill", DateScene.due, back)
        compose.showDated(bill, dateContext(listOf(bill), dates, toasts = toasts))

        removeDate()

        shows("Date removed")
        absent("Due Fri 29 Jan")
        compose.onNodeWithText("Sat 27 Feb").assertDoesNotExist()
        assertEquals(emptyList<MailDate>(), kept(dates, "bill"))
        compose.screenshot("read/date_removed")

        undo()
        shows("Due Fri 29 Jan")
        assertEquals(listOf(DateScene.due, back), kept(dates, "bill"))
    }

    @Test
    fun theMailStaysWithoutADateWhenItIsReadAgain() {
        val dates = mailDates("bill" to DateScene.due)
        compose.showDated(bill, dateContext(listOf(bill), dates, toasts = toasts))
        removeDate()
        absent("Due Fri 29 Jan")

        compose.runOnUiThread { dates.keep("bill", DateScene.due) }
        compose.waitForIdle()

        compose.onNodeWithText("Due Fri 29 Jan").assertDoesNotExist()
    }

    @Test
    fun removingAlsoSpeaksForTheOlderMailsDatesOfThatKindUntilUndo() {
        val dates = mailDates("extended" to DateScene.extended, "invoiced" to DateScene.due)
        compose.showDated(DateScene.threadRow, dateContext(DateScene.thread, dates, toasts = toasts))

        removeDate()

        absent("Due Fri")
        assertEquals(listOf(DateScene.due), kept(dates, "invoiced"))
        undo()
        shows("Due Fri 12 Feb")
    }

    @Test
    fun undoStillWorksOnceTheMailIsClosed() {
        val dates = mailDates("bill" to DateScene.due)
        val context = dateContext(listOf(bill), dates, toasts = toasts)
        var open by mutableStateOf(true)
        compose.show { DatedScreen(bill, context, open = open) }
        removeDate()
        compose.runOnUiThread { open = false }
        pass()
        compose.onNodeWithText("Betrag", substring = true).assertDoesNotExist()

        undo()

        assertEquals(listOf(DateScene.due), kept(dates, "bill"))
    }

    private companion object {
        const val SETTLED_MILLIS = 1_000L
    }
}
