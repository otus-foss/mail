package com.otusfoss.mail

import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import com.otusfoss.core.designsystem.theme.OtusTheme
import com.otusfoss.mail.core.files.AttachmentFiles
import com.otusfoss.mail.core.files.PickedFile
import com.otusfoss.mail.core.messages.domain.AttachmentBlob
import com.otusfoss.mail.core.messages.domain.ComposeRequest
import com.otusfoss.mail.core.messages.domain.MailSender
import com.otusfoss.mail.core.settings.domain.ActionBehavior
import com.otusfoss.mail.core.settings.presentation.TemplatesState
import com.otusfoss.mail.feature.compose.presentation.ComposeExits
import com.otusfoss.mail.feature.compose.presentation.ComposeServices
import com.otusfoss.mail.feature.compose.presentation.ComposeState
import com.otusfoss.mail.feature.compose.presentation.OutgoingDraft
import com.otusfoss.mail.feature.compose.presentation.screens.ComposeScreen
import kotlinx.datetime.LocalDateTime
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Send asks first when the text promises a file and the draft has none. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w360dp-h780dp-xxhdpi")
class ComposeAttachmentReminderTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()
    private var sends = 0
    private val invoice = PickedFile("Rechnung.pdf", "application/pdf", 1_572_864) { ByteArray(0) }

    @Test
    fun attachFilePicksOneAndTheNextSendGoesThrough() {
        open()
        send()
        compose.onNodeWithText("You wrote “anbei”, but no file is attached.").assertExists()
        compose.screenshot("compose/missing_attachment")
        button("Attach file").performClick()
        compose.onNodeWithText(QUESTION).assertDoesNotExist()
        compose.onNodeWithText("Rechnung.pdf").assertExists()
        assertEquals("Attaching does not send", 0, sends)
        send()
        assertEquals(1, sends)
    }

    @Test
    fun sendAnywaySendsWithoutAFile() {
        open()
        send()
        button("Send anyway").performClick()
        compose.waitForIdle()
        assertEquals(1, sends)
    }

    @Test
    fun tappingOutsideReturnsToTheDraft() {
        open()
        send()
        compose
            .onNodeWithContentDescription(
                "Dismiss $QUESTION",
            ).performTouchInput { click(topCenter + Offset(0f, 1f)) }
        compose.onNodeWithText(QUESTION).assertDoesNotExist()
        assertEquals(0, sends)
    }

    @Test
    fun aMissingSubjectIsAskedAboutFirst() {
        open(subject = "")
        send()
        compose.onNodeWithText(QUESTION).assertDoesNotExist()
        button("Send").performClick()
        compose.onNodeWithText(QUESTION).assertExists()
        assertEquals(0, sends)
        button("Send anyway").performClick()
        compose.waitForIdle()
        assertEquals(1, sends)
    }

    @Test
    fun withoutAFilePickerTheDialogOffersOnlyToSendOrCancel() {
        open(files = null)
        send()
        compose.onNodeWithText("Attach file").assertDoesNotExist()
        button("Cancel").performClick()
        assertEquals(0, sends)
        send()
        button("Send anyway").performClick()
        compose.waitForIdle()
        assertEquals(1, sends)
    }

    private fun send() {
        compose.onNode(hasContentDescription("Send, to Ada") and hasClickAction()).performClick()
        compose.waitForIdle()
    }

    private fun button(label: String) = compose.onNode(hasText(label) and hasClickAction())

    /** A mail to Ada that says "anbei", with no file yet. */
    private fun open(
        subject: String = "Rechnung Dezember",
        files: AttachmentFiles? = AttachmentFiles { listOf(invoice) },
    ) {
        compose.show {
            OtusTheme {
                val scope = rememberCoroutineScope()
                val state =
                    remember {
                        ComposeState(
                            ComposeServices(
                                TwoAccountDrafts(),
                                { _, _ -> emptyList() },
                                uploads = { account, _, _ -> Result.success(AttachmentBlob(account, "b1")) },
                                files = files,
                            ),
                            scope,
                            ComposeRequest.New(to = listOf(MailSender("Ada", "ada@example.com")), subject = subject),
                            TwoAccountOrigin,
                            saveDelayMillis = 60_000,
                        )
                    }
                ComposeScreen(state, ActionBehavior(), emptyList(), CountingExits { sends++ }, TemplatesState()) {}
            }
        }
        compose.waitForIdle()
        compose.onNodeWithContentDescription("Write your message").performTextInput("Hallo Ada, anbei die Rechnung.")
        compose.waitForIdle()
    }

    private class CountingExits(
        private val onSend: () -> Unit,
    ) : ComposeExits by NoExits {
        override fun send(
            draft: OutgoingDraft,
            at: LocalDateTime?,
        ) = onSend()
    }

    private companion object {
        const val QUESTION = "Send without an attachment?"
    }
}
