package com.otusfoss.mail

import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import com.otusfoss.core.storage.InMemoryStringMapStore
import com.otusfoss.mail.app.App
import com.otusfoss.mail.app.MailPlatform
import com.otusfoss.mail.core.reminders.domain.Reminder
import com.otusfoss.mail.core.reminders.domain.ReminderStore
import com.otusfoss.mail.core.storage.DeviceStore
import kotlinx.coroutines.CancellationException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.time.Clock
import kotlin.time.Duration.Companion.days

/** Remind me through the whole app: from the open mail and from Write to the Reminders page. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w390dp-h844dp-xxhdpi")
class ReminderFlowTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()
    private val reminders = DeviceStore(InMemoryStringMapStore(), ReminderStore)
    private val server = FakeFolderServer()

    @Test
    fun remindedMailLeavesTheInboxAndWaitsOnTheRemindersPage() {
        open()
        compose.onNodeWithText("Welcome").performClick()
        button("More actions").performClick()
        compose.onNodeWithText("Remind me").performClick()
        compose.onNodeWithText("Tomorrow", substring = true).performClick()
        waitForReminder()

        compose.waitForNode(hasText("Your inbox is empty"))
        button("Open navigation").performClick()
        compose.onNodeWithText("Reminders", useUnmergedTree = true).performClick()
        compose.waitForNode(hasText("Welcome"))
    }

    @Test
    fun aToastSaysWhenTheMailComesBackAndUndoKeepsItInTheInbox() {
        open()
        compose.onNodeWithText("Welcome").performClick()
        button("More actions").performClick()
        compose.onNodeWithText("Remind me").performClick()
        compose.waitForNode(hasText("Tomorrow", substring = true))
        // Idling would run the toast's countdown to its end.
        compose.mainClock.autoAdvance = false
        compose.onNodeWithText("Tomorrow", substring = true).performClick()
        compose.waitFor {
            compose.mainClock.advanceTimeByFrame()
            compose.onAllNodes(hasText("Undo")).fetchSemanticsNodes().isNotEmpty()
        }
        compose.mainClock.advanceTimeBy(SETTLE_MILLIS)
        compose.onNodeWithText("Reminds you tomorrow, 8:00").assertExists()
        compose.onNodeWithText("Your inbox is empty").assertExists()
        compose.screenshot("reminders/toast")

        compose.onNodeWithText("Undo").performClick()
        compose.mainClock.autoAdvance = true
        compose.waitForNode(hasText("Welcome"))
        assertTrue(reminders.read().isEmpty())
    }

    @Test
    fun aDraftIsSavedBeforeItsReminder() {
        server.folders += """{"id": "dr", "name": "Drafts", "role": "drafts"}"""
        open()
        button("New mail").performClick()
        button("More options").performClick()
        compose.onNodeWithText("Remind me").assertDoesNotExist()
        compose.onNodeWithText("Signature").performClick()

        compose.onNodeWithContentDescription("Subject").performTextInput("Trip plan")
        button("More options").performClick()
        compose.onNodeWithText("Remind me").performClick()
        compose.onNodeWithText("Tomorrow", substring = true).performClick()
        waitForReminder()

        val reminder = reminders.read().values.single()
        assertTrue(reminder.draft)
        assertEquals("ada" to "draft1", reminder.loginId to reminder.emailId)
        compose.onNodeWithContentDescription("Subject").assertExists()
    }

    /** An account removal cancels the check that is running, as the first one here. */
    @Test
    fun aCancelledCheckDoesNotStopTheNextOne() {
        val later = Clock.System.now() + 1.days
        val waiting = Reminder("ada", "m1", later.toEpochMilliseconds(), setMillis = 0)
        reminders.write(mapOf(waiting.mail to waiting))
        var checks = 0
        val host =
            MailPlatform(
                wakeReminders = {
                    checks++
                    if (checks == 1) throw CancellationException("Account changed")
                },
            )
        val services = server.services(host = host, reminders = reminders)
        compose.show { App(services = services) }
        compose.waitFor { checks == 1 }

        services.visibility.hide()
        compose.waitForIdle()
        services.visibility.show()
        compose.waitFor { checks == 2 }
    }

    private fun open() {
        compose.show { App(services = server.services(reminders = reminders)) }
        compose.waitForNode(hasText("Welcome"))
    }

    private fun button(label: String) = compose.onNode(hasContentDescription(label) and hasClickAction())

    /** The app saves on the main thread, which the test has to let run. */
    private fun waitForReminder() =
        compose.waitFor {
            compose.waitForIdle()
            reminders.read().size == 1
        }

    private companion object {
        /** Long enough for the message to close and the toast to arrive, well inside its countdown. */
        const val SETTLE_MILLIS = 1_000L
    }
}
