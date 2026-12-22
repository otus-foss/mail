package com.otusfoss.mail

import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.otusfoss.core.storage.InMemoryStringMapStore
import com.otusfoss.mail.app.App
import com.otusfoss.mail.core.dates.domain.DateKind
import com.otusfoss.mail.core.dates.domain.DateSource
import com.otusfoss.mail.core.dates.domain.MailDate
import com.otusfoss.mail.core.reminders.domain.ReminderStore
import com.otusfoss.mail.core.remoteimages.domain.MessageKey
import com.otusfoss.mail.core.storage.DeviceStore
import kotlinx.datetime.DatePeriod
import kotlinx.datetime.TimeZone
import kotlinx.datetime.plus
import kotlinx.datetime.todayIn
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import kotlin.time.Clock

/**
 * Remind me on a deadline through the whole app: the strip and the Reminders page show and change the
 * one reminder of the conversation.
 */
@RunWith(RobolectricTestRunner::class)
class DateRemindFlowTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()
    private val reminders = DeviceStore(InMemoryStringMapStore(), ReminderStore)
    private val server = FakeFolderServer()

    /** A day to pay by, five days from now, on the clock the app follows. */
    private val due =
        MailDate(
            DateKind.Due,
            Clock.System.todayIn(TimeZone.currentSystemDefault()).plus(DatePeriod(days = 5)),
            source = DateSource.Booking,
        )

    @Test
    fun theStripSetsChangesAndRemovesTheOneReminder() {
        open()
        compose.onNodeWithText("Welcome").performClick()
        compose.waitForNode(hasText("In 5 days"))
        compose.onNodeWithText("Remind me").performClick()
        compose.onNodeWithText("Tomorrow morning").performClick()
        compose.waitFor { reminders.read().size == 1 }
        compose.waitForNode(hasText("Your inbox is empty"))

        openFromReminders()
        compose.waitForNode(hasText("Reminds you", substring = true))
        compose.onNodeWithText("Change").performClick()
        compose.onNodeWithText("Remove reminder").performClick()
        compose.waitFor { reminders.read().isEmpty() }

        compose.waitForNode(hasText("No reminders"))
        compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }
        compose.waitForNode(hasText("Welcome"))
        compose.onNodeWithText("Welcome").performClick()
        compose.waitForNode(hasText("In 5 days"))
        compose.onNodeWithText("Remind me").assertExists()
    }

    private fun openFromReminders() {
        button("Open navigation").performClick()
        compose.onNodeWithText("Reminders", useUnmergedTree = true).performClick()
        compose.waitForNode(hasText("Welcome"))
        compose.onNodeWithText("Welcome").performClick()
    }

    private fun open() {
        val services = server.services(reminders = reminders)
        // A date the user set, which reading the mail's body again leaves alone.
        services.dates.kept.change(MessageKey("ada", "m1"), due, due)
        compose.show { App(services = services) }
        compose.waitForNode(hasText("Welcome"))
    }

    private fun button(label: String) = compose.onNode(hasContentDescription(label) and hasClickAction())
}
