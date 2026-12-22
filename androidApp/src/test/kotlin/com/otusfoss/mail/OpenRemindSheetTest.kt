package com.otusfoss.mail

import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.Dp
import com.otusfoss.mail.app.MailServices
import com.otusfoss.mail.core.remoteimages.domain.MessageKey
import kotlinx.datetime.DatePeriod
import kotlinx.datetime.plus
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** The Remind me sheet while it is open: what it offers follows the mail's date. */
@RunWith(RobolectricTestRunner::class)
class OpenRemindSheetTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()
    private val app = DateRemindApp(compose)
    private val mail = MessageKey("ada", "m1")

    @Test
    fun theDayBeforeFollowsADateThatMoves() {
        val services = openTheSheet()
        val moved = app.due.copy(day = app.due.day.plus(DatePeriod(days = 10)))

        compose.runOnUiThread { services.dates.kept.change(mail, app.due, moved) }
        compose.waitForIdle()

        app.chooseTheDayBefore(moved)
    }

    @Test
    fun theRowsUnderADateThatGoesSlideUp() {
        val services = openTheSheet()
        val before = top("Tomorrow morning")

        compose.mainClock.autoAdvance = false
        compose.runOnUiThread { services.dates.kept.remove(mail) }
        // The first frames take the change in, then the row folds.
        repeat(2) {
            compose.mainClock.advanceTimeByFrame()
            compose.waitForIdle()
        }
        compose.mainClock.advanceTimeBy(HALF_WAY_MILLIS)

        val between = top("Tomorrow morning")
        // The row that goes is still folding away, and can no longer be chosen.
        compose.onNodeWithText(DAY_BEFORE).assertExists()
        compose.onNode(hasText(DAY_BEFORE) and hasClickAction()).assertDoesNotExist()
        compose.mainClock.autoAdvance = true
        compose.waitForNoNode(hasText(DAY_BEFORE))
        val after = top("Tomorrow morning")
        assertTrue("$before, then $between, then $after", after < between && between < before)
    }

    private fun openTheSheet(): MailServices {
        val services = app.open()
        compose.onNodeWithText("Welcome").performClick()
        compose.waitForNode(hasText("In 5 days"))
        app.remindMeInTheMenu()
        compose.waitForNode(hasText(DAY_BEFORE))
        return services
    }

    private fun top(text: String): Dp = compose.onNodeWithText(text).getBoundsInRoot().top

    private companion object {
        const val DAY_BEFORE = "The day before"

        /** Inside the time a row takes to fold away. */
        const val HALF_WAY_MILLIS = 100L
    }
}
