package com.otusfoss.mail

import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.performClick
import com.otusfoss.mail.core.messages.domain.ActionBarMode
import com.otusfoss.mail.core.settings.domain.ActionBehavior
import com.otusfoss.mail.core.settings.domain.MailBehavior
import com.otusfoss.mail.core.settings.presentation.MailBehaviorState
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Settings › Mail behavior › Action bar, its editor, the action picker, and the copy sheet. */
@RunWith(RobolectricTestRunner::class)
class ActionBarSettingsScreenshotTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()
    private val behavior = MailBehaviorState()

    private fun open(
        state: MailBehaviorState = behavior,
        vararg rows: String,
    ) = compose.showSettingsPage(state, "Mail behavior", "Action bar", *rows)

    /** The topmost button labeled [label], such as one in the editor's preview over the page's cards. */
    private fun top(label: String) =
        compose.onAllNodes(hasContentDescription(label) and hasClickAction()).onLast().performClick()

    @Test
    fun perScreenBars() {
        open()
        compose.screenshot("settings/action_bar")
    }

    @Test
    fun oneBarEverywhere() {
        val fixed = MailBehavior(actions = ActionBehavior(barMode = ActionBarMode.Fixed))
        open(MailBehaviorState(initial = fixed))
        compose.screenshot("settings/action_bar_fixed")
    }

    @Test
    fun layoutSheet() {
        open(behavior, "Layout")
        compose.screenshot("settings/action_bar_layout_sheet")
    }

    @Test
    fun editSheet() {
        open(behavior, "Open message")
        compose.screenshot("settings/action_bar_edit_sheet")
    }

    @Test
    fun actionPicker() {
        open(behavior, "Open message")
        top("Delete")
        compose.screenshot("settings/action_bar_picker")
    }

    @Test
    fun copySheet() {
        open(behavior, "Open message")
        top("Copy to other screens")
        compose.screenshot("settings/action_bar_copy_sheet")
    }
}
