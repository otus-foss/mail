package com.otusfoss.mail

import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.otusfoss.mail.core.messages.domain.MailAction
import com.otusfoss.mail.core.settings.domain.ActionBehavior
import com.otusfoss.mail.core.settings.domain.MailBehavior
import com.otusfoss.mail.core.settings.presentation.MailBehaviorState
import org.junit.Assert.assertFalse
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Settings › Mail behavior, and the choice sheets its Inbox and Actions rows open. */
@RunWith(RobolectricTestRunner::class)
class MailBehaviorScreenshotTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()
    private val behavior = MailBehaviorState()

    @Test
    fun defaultPage() {
        compose.showSettingsPage(behavior, "Mail behavior")
        compose.screenshot("settings/mail_behavior")
    }

    @Test
    fun changedSwipes() {
        val changed = MailBehavior(actions = ActionBehavior(startToEnd = MailAction.Archive, endToStart = null))
        compose.showSettingsPage(MailBehaviorState(initial = changed), "Mail behavior")
        compose.onNodeWithText("Show quoted text").performScrollTo()
        compose.screenshot("settings/mail_behavior_swipes")
    }

    @Test
    fun findingDatesTurnsOffInTheReadingSection() {
        compose.showSettingsPage(behavior, "Mail behavior")
        compose.onNodeWithText("Find dates in mail").performScrollTo()
        compose.screenshot("settings/mail_behavior_reading")

        compose.onNodeWithText("Find dates in mail").performClick()

        compose.runOnIdle { assertFalse(behavior.behavior.read.findDates) }
    }

    @Test
    fun inboxShowsSheet() {
        compose.showSettingsPage(behavior, "Mail behavior", "Inbox shows")
        compose.screenshot("settings/inbox_shows_sheet")
    }

    @Test
    fun pillsSheet() {
        compose.showSettingsPage(behavior, "Mail behavior", "Pills")
        compose.screenshot("settings/pills_sheet")
    }

    @Test
    fun swipeSheet() {
        compose.showSettingsPage(behavior, "Mail behavior", "Swipe right")
        compose.screenshot("settings/swipe_sheet")
    }

    @Test
    fun startPageSheet() {
        compose.showSettingsPage(behavior, "Mail behavior", "Start page")
        compose.screenshot("settings/start_page_sheet")
    }
}
