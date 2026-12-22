package com.otusfoss.mail

import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import kotlinx.datetime.DatePeriod
import kotlinx.datetime.LocalTime
import kotlinx.datetime.atTime
import kotlinx.datetime.plus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.util.TimeZone as JavaTimeZone

/**
 * Remind me on a deadline through the whole app: the strip and the Reminders page show and change the
 * one reminder of the mail.
 */
@RunWith(RobolectricTestRunner::class)
class DateRemindFlowTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()
    private val app = DateRemindApp(compose)

    @Test
    fun theStripSetsChangesAndRemovesTheOneReminder() {
        app.open()
        compose.onNodeWithText("Welcome").performClick()
        compose.waitForNode(hasText("In 5 days"))
        compose.onNodeWithText("Remind me").performClick()
        compose.onNodeWithText("Tomorrow morning").performClick()
        compose.waitFor { app.reminders.read().size == 1 }
        compose.waitForNode(hasText("Your inbox is empty"))

        app.openFromReminders()
        compose.waitForNode(hasText("Reminds you", substring = true))
        compose.onNodeWithText("Change").performClick()
        compose.onNodeWithText("Remove reminder").performClick()
        compose.waitFor { app.reminders.read().isEmpty() }

        compose.waitForNode(hasText("No reminders"))
        compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }
        compose.waitForNode(hasText("Welcome"))
        compose.onNodeWithText("Welcome").performClick()
        compose.waitForNode(hasText("In 5 days"))
        compose.onNodeWithText("Remind me").assertExists()
    }

    @Test
    fun undoInTheToastBringsTheStripBackToRemindMe() {
        app.open()
        compose.onNodeWithText("Welcome").performClick()
        compose.waitForNode(hasText("In 5 days"))
        compose.onNodeWithText("Remind me").performClick()
        app.chooseAndUndo("Tomorrow morning")

        compose.waitForNode(hasText("Welcome"))
        assertTrue(app.reminders.read().isEmpty())
        compose.onNodeWithText("Welcome").performClick()
        compose.waitForNode(hasText("In 5 days"))
        compose.onNodeWithText("Remind me").assertExists()
    }

    @Test
    fun undoInTheToastBringsTheEarlierTimeBackToTheStrip() {
        val earlier =
            app.waitingAt(
                app.due.day
                    .plus(DatePeriod(days = -2))
                    .atTime(LocalTime(hour = 9, minute = 0)),
            )
        app.open(showing = "Your inbox is empty")
        app.openFromReminders()
        compose.waitForNode(hasText("Reminds you", substring = true))
        val line = app.stripText()
        compose.onNodeWithText("Change").performClick()
        app.chooseAndUndo("Tomorrow morning")

        compose.waitFor { app.waitingFor() == earlier }
        compose.waitForNode(hasText("Welcome"))
        compose.onNodeWithText("Welcome").performClick()
        compose.waitForNode(hasText("Reminds you", substring = true))
        assertEquals(line, app.stripText())
        compose.onNodeWithText("Change").assertExists()
    }

    @Test
    fun theOpenStripsTimeFollowsAChangeOfTimeZone() {
        val home = JavaTimeZone.getDefault()
        try {
            JavaTimeZone.setDefault(JavaTimeZone.getTimeZone("GMT"))
            app.waitingAt(
                app.due.day
                    .plus(DatePeriod(days = -2))
                    .atTime(LocalTime(hour = 9, minute = 0)),
            )
            val services = app.open(showing = "Your inbox is empty")
            app.openFromReminders()
            compose.waitForNode(hasText(", 9:00", substring = true))

            JavaTimeZone.setDefault(JavaTimeZone.getTimeZone("GMT+02:00"))
            // Mail reads the clock and its zone again when it comes back to the screen.
            services.visibility.hide()
            compose.waitForIdle()
            services.visibility.show()

            compose.waitForNode(hasText(", 11:00", substring = true))
        } finally {
            JavaTimeZone.setDefault(home)
        }
    }

    @Test
    fun theStripsSheetSetsTheDayBefore() {
        app.open()
        compose.onNodeWithText("Welcome").performClick()
        compose.waitForNode(hasText("In 5 days"))
        compose.onNodeWithText("Remind me").performClick()
        app.chooseTheDayBefore()
    }

    @Test
    fun theSheetOpenedFromTheListLeadsWithTheDayBeforeToo() {
        app.open()
        compose.onNodeWithText("Welcome").performTouchInput { longClick() }
        app.button("All actions").performClick()
        compose.onNodeWithText("Remind me").performClick()

        compose.waitForNode(hasText("The day before"))
    }
}
