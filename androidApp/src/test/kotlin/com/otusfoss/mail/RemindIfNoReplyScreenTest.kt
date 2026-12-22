package com.otusfoss.mail

import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.otusfoss.core.designsystem.theme.OtusTheme
import com.otusfoss.core.designsystem.theme.colors.ThemeBase
import com.otusfoss.mail.core.messages.domain.ComposeRequest
import com.otusfoss.mail.core.messages.domain.Draft
import com.otusfoss.mail.core.messages.domain.MailSender
import com.otusfoss.mail.core.messages.domain.ReplyWait
import com.otusfoss.mail.core.settings.domain.ActionBehavior
import com.otusfoss.mail.feature.compose.presentation.ComposeAccount
import com.otusfoss.mail.feature.compose.presentation.ComposeOrigin
import com.otusfoss.mail.feature.compose.presentation.ComposeServices
import com.otusfoss.mail.feature.compose.presentation.ComposeState
import com.otusfoss.mail.feature.compose.presentation.reopening
import com.otusfoss.mail.feature.compose.presentation.screens.ComposeScreen
import kotlinx.datetime.LocalDateTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Remind if no reply on the compose page: its row in the ⋯ menu, the sheet, and the notice above the bar. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w360dp-h780dp-xxhdpi")
class RemindIfNoReplyScreenTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()
    private lateinit var state: ComposeState
    private val draft =
        Draft(
            "a1",
            from = MailSender("Alex Rivera", "this@companya.example", "a1"),
            to = listOf(MailSender("Mara König", "mara@koenig.example")),
            subject = "Budget for the trade fair",
            body = "Hi Mara,\n\nHere is the budget for the trade fair. Can you sign it off by Friday?\n\nAlex",
        )

    private fun open(
        replyWait: ReplyWait? = null,
        sendAt: LocalDateTime? = null,
        theme: ThemeBase = ThemeBase.Otus,
        remindsReplies: Boolean = true,
    ) {
        val request = ComposeRequest.Resume(draft, ComposeRequest.New(), sendAt = sendAt, replyWait = replyWait)
        val scheduling = NoScheduling(maxDelaySeconds = 30L * 24 * 60 * 60)
        val services =
            ComposeServices(TwoAccountDrafts(), { _, _ -> emptyList() }, scheduling, remindsReplies = remindsReplies)
        val origin =
            ComposeOrigin("a1", listOf(ComposeAccount("a1", "Company A")), listOf("this@companya.example")) { FRIDAY }
        compose.show {
            OtusTheme(palette(theme)) {
                val scope = rememberCoroutineScope()
                state = remember { ComposeState(services, scope, request, origin, saveDelayMillis = 60_000) }
                ComposeScreen(state, ActionBehavior(), emptyList(), NoExits) {}
            }
        }
        compose.waitForIdle()
    }

    private fun openMenu() = compose.onNodeWithContentDescription("More options").performClick()

    private fun row(text: String) = compose.onNode(hasText(text) and hasClickAction())

    @Test
    fun theMenuRowOpensTheSheetWhichSetsAReminder() {
        open()
        openMenu()
        compose.screenshot("compose/remind_menu")
        row("Remind if no reply").performClick()
        compose.onNodeWithText("Mon, 8:00").assertExists()
        compose.onNodeWithText("Don't remind").assertDoesNotExist()
        compose.screenshot("compose/remind_sheet")
        row("In a week").performClick()
        compose.onNodeWithText("Reminds Fri Nov 6 if no reply").assertExists()
        assertEquals(ReplyWait.Days(7), state.reopening().replyWait)
        compose.screenshot("compose/remind_set")
    }

    @Test
    fun changeChecksTheWaitInUseAndTakesItOff() {
        open(ReplyWait.Days(7))
        row("Change").performClick()
        row("In a week").assertIsSelected()
        compose.screenshot("compose/remind_change")
        row("Don't remind").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("Reminds", substring = true).assertDoesNotExist()
        assertNull(state.reopening().replyWait)
    }

    @Test
    fun aScheduledSendMovesTheReminder() {
        open(ReplyWait.Days(7), MONDAY)
        compose.onNodeWithText("Reminds Mon Nov 9 if no reply").assertExists()
        compose.screenshot("compose/remind_scheduled")
    }

    @Test
    fun aPickedDateAndTimeSetsTheReminder() {
        open()
        openMenu()
        row("Remind if no reply").performClick()
        row("Pick date and time").performClick()
        row("Go").performClick()
        row("Remind").performClick()
        compose.waitForIdle()
        // The chooser starts at the first time after the send, today at 14:35.
        assertEquals(ReplyWait.Until(LocalDateTime(2026, 10, 30, 14, 35)), state.reopening().replyWait)
        row("Change").performClick()
        row("Pick date and time").assertIsSelected()
    }

    @Test
    fun theMenuLeavesTheRowOutWhereMailSetsNoReminders() {
        open(remindsReplies = false)
        openMenu()
        assertEquals(0, compose.onAllNodesWithText("Remind if no reply").fetchSemanticsNodes().size)
    }

    @Test
    fun light() {
        open(ReplyWait.Days(7), theme = ThemeBase.Light)
        compose.screenshot("compose/remind_set_light")
        row("Change").performClick()
        compose.screenshot("compose/remind_change_light")
    }

    @Test
    fun black() {
        open(ReplyWait.Days(7), MONDAY, ThemeBase.Black)
        compose.screenshot("compose/remind_scheduled_black")
        compose.onNodeWithContentDescription("More options").performClick()
        row("Remind if no reply").performClick()
        compose.screenshot("compose/remind_change_black")
    }

    /** With large text the notice keeps its button and fades its text out. */
    @Test
    @Config(qualifiers = "w360dp-h780dp-xxhdpi", fontScale = 2f)
    fun largeText() {
        open(ReplyWait.Days(7))
        compose.screenshot("compose/remind_set_large_text")
        row("Change").performClick()
        compose.screenshot("compose/remind_change_large_text")
    }

    @Test
    @Config(qualifiers = "ar-ldrtl-w360dp-h780dp-xxhdpi")
    fun rightToLeft() {
        open(ReplyWait.Days(7))
        compose.screenshot("compose/remind_set_rtl")
        row("Change").performClick()
        compose.screenshot("compose/remind_change_rtl")
    }

    private companion object {
        val FRIDAY = LocalDateTime(2026, 10, 30, 14, 30)
        val MONDAY = LocalDateTime(2026, 11, 2, 8, 0)
    }
}
