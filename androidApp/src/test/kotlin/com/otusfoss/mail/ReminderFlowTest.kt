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
import com.otusfoss.mail.core.reminders.domain.ReminderStore
import com.otusfoss.mail.core.storage.DeviceStore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Remind me through the whole app: from the open mail and from Write to the Reminders page. */
@RunWith(RobolectricTestRunner::class)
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
}
