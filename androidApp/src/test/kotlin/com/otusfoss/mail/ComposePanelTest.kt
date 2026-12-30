package com.otusfoss.mail

import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeDown
import androidx.test.espresso.Espresso
import com.otusfoss.core.designsystem.theme.OtusTheme
import com.otusfoss.core.designsystem.theme.colors.ThemeBase
import com.otusfoss.mail.core.files.PickedFile
import com.otusfoss.mail.core.files.UploadException
import com.otusfoss.mail.core.files.UploadFailure
import com.otusfoss.mail.core.messages.domain.AttachmentBlob
import com.otusfoss.mail.core.messages.domain.ComposeRequest
import com.otusfoss.mail.core.messages.domain.Draft
import com.otusfoss.mail.core.messages.domain.DraftAttachment
import com.otusfoss.mail.core.messages.domain.MailSender
import com.otusfoss.mail.core.messages.domain.ReplyWait
import com.otusfoss.mail.core.settings.domain.ActionBehavior
import com.otusfoss.mail.core.settings.presentation.TemplatesState
import com.otusfoss.mail.feature.compose.presentation.ComposeAccount
import com.otusfoss.mail.feature.compose.presentation.ComposeOrigin
import com.otusfoss.mail.feature.compose.presentation.ComposeServices
import com.otusfoss.mail.feature.compose.presentation.ComposeState
import com.otusfoss.mail.feature.compose.presentation.screens.ComposeScreen
import kotlinx.datetime.LocalDateTime
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The writing panel grown over the mail, and the one line above the bar that opens it. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w412dp-h892dp-xxhdpi")
class ComposePanelTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()
    private lateinit var state: ComposeState

    @Test
    fun theLineAboveTheBarOpensThePanelAndBackClosesIt() {
        open()
        compose.screenshot("compose/panel_closed")
        summary().performClick()
        compose.waitForIdle()
        listOf("Grace Hopper", "Ada Lovelace", "Jon Bell", "3 files", "Mon Nov 2, 8:00", "Mon Nov 9 if no reply")
            .forEach { compose.onNode(hasText(it) or hasContentDescription(it, substring = true)).assertIsDisplayed() }
        compose.screenshot("compose/panel_open")

        Espresso.pressBack()
        compose.waitForIdle()
        compose.onNodeWithText("Send later").assertDoesNotExist()
    }

    @Test
    fun light() {
        open(theme = ThemeBase.Light)
        compose.screenshot("compose/panel_closed_light")
        summary().performClick()
        compose.screenshot("compose/panel_open_light")
    }

    @Test
    @Config(qualifiers = "w412dp-h892dp-xxhdpi", fontScale = 2f)
    fun largeText() {
        open()
        summary().performClick()
        compose.screenshot("compose/panel_open_large_text")
    }

    @Test
    fun aDragOpensThePanelWithOnlyWhatTheMailHas() {
        open(draft = DRAFT.copy(cc = emptyList(), bcc = emptyList(), attachments = emptyList()), plan = false)
        compose.onNodeWithText("Reminds", substring = true).assertDoesNotExist()
        compose.onNodeWithText("New message").performTouchInput { swipeDown(endY = bottom + DRAG) }
        compose.waitForIdle()
        compose.onNodeWithText("From").assertIsDisplayed()
        listOf("Cc", "Bcc", "Files", "Send later", "Reminder")
            .forEach { compose.onNodeWithText(it).assertDoesNotExist() }
        compose.screenshot("compose/panel_open_short")
    }

    @Test
    fun aPersonLeadsBackToTheirLine() {
        open()
        summary().performClick()
        compose.onNode(hasContentDescription("Jon Bell", substring = true) and hasClickAction()).performClick()
        compose.waitForIdle()
        compose.onNodeWithText("From").assertDoesNotExist()
        compose.onNodeWithContentDescription("Cc").assertIsDisplayed()
    }

    @Test
    fun theTimesOpenTheirSheetsAndTheFilesTheirPlace() {
        open()
        summary().performClick()
        compose.onNode(hasContentDescription("Send later", substring = true)).performClick()
        compose.onNodeWithText("Pick date and time").assertExists()
        compose.dismissSheet("Send later")
        compose.onNode(hasContentDescription("Reminder", substring = true)).performClick()
        compose.onNodeWithText("Don't remind").performClick()
        compose.waitForIdle()
        assertEquals(null, state.reminder.wait)
        compose.onNodeWithText("Reminder").assertDoesNotExist()
        compose.onNode(hasContentDescription("3 files", substring = true)).performClick()
        compose.waitForIdle()
        compose.onNodeWithText("Files").assertDoesNotExist()
        compose.onNodeWithText("Budget.xlsx").assertIsDisplayed()
    }

    @Test
    fun aFileThatFailsTakesTheLineUntilItIsThere() {
        var works = false
        open(failing = DRAFT.attachments.take(1).map { it.copy(blob = null) }) { works }
        compose.waitForNode(hasText("Budget.xlsx couldn't upload"))
        summary().assertDoesNotExist()
        compose.screenshot("compose/panel_stopped")
        works = true
        compose.onNode(hasText("Retry") and hasClickAction()).performClick()
        compose.waitForNoNode(hasText("Budget.xlsx couldn't upload"))
        summary().assertExists()
    }

    private fun summary() = compose.onNode(hasText("reminds Mon Nov 9", substring = true) and hasClickAction())

    private fun open(
        draft: Draft = DRAFT,
        plan: Boolean = true,
        theme: ThemeBase = ThemeBase.Otus,
        failing: List<DraftAttachment> = emptyList(),
        works: () -> Boolean = { true },
    ) {
        val request =
            ComposeRequest.Resume(
                draft.copy(attachments = failing + draft.attachments.drop(failing.size)),
                ComposeRequest.New(),
                failing.associate { it.id to PickedFile(it.name, it.type, it.size) { ByteArray(1) } },
                sendAt = MONDAY.takeIf { plan },
                replyWait = ReplyWait.Days(7).takeIf { plan },
            )
        val services =
            ComposeServices(
                TwoAccountDrafts(),
                { _, _ -> emptyList() },
                NoScheduling(maxDelaySeconds = 30L * 24 * 60 * 60),
                uploads = { account, _, _ ->
                    if (works()) {
                        Result.success(AttachmentBlob(account, "b9"))
                    } else {
                        Result.failure(UploadException(UploadFailure.Failed))
                    }
                },
                files = { emptyList() },
            )
        val origin =
            ComposeOrigin("a1", listOf(ComposeAccount("a1", "Company A")), listOf("this@companya.example")) { FRIDAY }
        compose.show {
            OtusTheme(palette(theme)) {
                val scope = rememberCoroutineScope()
                state = remember { ComposeState(services, scope, request, origin, saveDelayMillis = 60_000) }
                ComposeScreen(state, ActionBehavior(), emptyList(), NoExits, TemplatesState()) {}
            }
        }
        compose.waitForIdle()
    }

    private companion object {
        val FRIDAY = LocalDateTime(2026, 10, 30, 14, 30)
        val MONDAY = LocalDateTime(2026, 11, 2, 8, 0)
        const val DRAG = 900f

        fun file(
            name: String,
            type: String,
            size: Long,
        ) = DraftAttachment(name, name, type, size, AttachmentBlob("a1", name))

        val DRAFT =
            Draft(
                "a1",
                from = MailSender("Alex Rivera", "this@companya.example", "a1"),
                to =
                    listOf(
                        MailSender("Grace Hopper", "grace@example.com"),
                        MailSender("Ada Lovelace", "ada@example.com"),
                    ),
                cc = listOf(MailSender("Jon Bell", "jon@example.com")),
                bcc = listOf(MailSender("Alex Rivera", "alex@example.org")),
                subject = "Q4 launch plan",
                body =
                    "Hi all,\n\nhere is the plan with the numbers for October. Can you look at your part before " +
                        "Thursday? The floor plan is in the second file.\n\nIf something is missing, tell me by " +
                        "Wednesday.\n\nAlex",
                attachments =
                    listOf(
                        file("Budget.xlsx", "application/vnd.ms-excel", 48_000),
                        file("Floor plan.pdf", "application/pdf", 1_572_864),
                        file("Launch.pptx", "application/vnd.ms-powerpoint", 4_200_000),
                    ),
            )
    }
}
