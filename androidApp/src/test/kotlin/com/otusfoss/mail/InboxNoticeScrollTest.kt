package com.otusfoss.mail

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollToIndex
import com.otusfoss.core.designsystem.theme.OtusTheme
import com.otusfoss.core.designsystem.theme.colors.FolderColor
import com.otusfoss.core.designsystem.theme.colors.OtusColors
import com.otusfoss.mail.core.mailbox.MailboxRole
import com.otusfoss.mail.core.messages.domain.MailLocation
import com.otusfoss.mail.core.messages.domain.MailMessage
import com.otusfoss.mail.core.messages.domain.MailSender
import com.otusfoss.mail.core.messages.domain.ReceivedAt
import com.otusfoss.mail.core.messages.presentation.ListNudge
import com.otusfoss.mail.feature.inbox.presentation.InboxStatus
import com.otusfoss.mail.feature.inbox.presentation.screens.InboxScreen
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** What a notice or the folder color nudge does to the list when it comes and goes above the first row. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w412dp-h892dp-xxhdpi")
class InboxNoticeScrollTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

    private var messages by mutableStateOf((1..40).map(::message))
    private var notice by mutableStateOf<String?>(null)
    private var nudge by mutableStateOf<ListNudge?>(null)
    private var listShown by mutableStateOf(true)

    @Test
    fun aListAtItsTopShowsTheNoticeThatComes() {
        show()
        val top = topOf("Subject 1")

        notice = NOTICE
        compose.waitForIdle()

        compose.onNodeWithText(NOTICE).assertIsDisplayed()
        assertTrue("the notice stands behind the pills", topOf(NOTICE) >= top - ROW_PADDING)
        assertTrue("the first row makes room", topOf("Subject 1") > top)
        compose.screenshot("inbox/notice_above_rows")
    }

    @Test
    fun aListAtItsTopShowsTheNudgeThatComes() {
        show()
        val top = topOf("Subject 1")

        nudge = NUDGE
        compose.waitForIdle()

        compose.onNodeWithText(NUDGE_TITLE).assertIsDisplayed()
        assertTrue("the card stands behind the pills", topOf(NUDGE_TITLE) >= top)
        compose.screenshot("inbox/nudge_above_rows")
    }

    @Test
    fun aScrolledListStaysWhenTheNoticeComesAndGoes() {
        show()
        scrollTo(12)
        val top = topOf("Subject 14")

        notice = NOTICE
        compose.waitForIdle()
        assertEquals(top, topOf("Subject 14"), TOLERANCE)
        notice = null
        compose.waitForIdle()
        assertEquals(top, topOf("Subject 14"), TOLERANCE)
    }

    @Test
    fun aNoticeThatWentWhileAMailWasOpenMovesNoRow() {
        notice = NOTICE
        show()
        scrollTo(12)
        val top = topOf("Subject 14")

        returnAfter { notice = null }

        assertEquals(top, topOf("Subject 14"), TOLERANCE)
    }

    @Test
    fun aNudgeAnsweredWhileAMailWasOpenMovesNoRow() {
        nudge = NUDGE
        show()
        scrollTo(12)
        val top = topOf("Subject 14")

        returnAfter { nudge = null }

        assertEquals(top, topOf("Subject 14"), TOLERANCE)
    }

    @Test
    fun aListAtItsTopStaysThereWhenTheNoticeGoes() {
        show()
        val top = topOf("Subject 1")
        notice = NOTICE
        compose.waitForIdle()

        returnAfter { notice = null }

        assertEquals(top, topOf("Subject 1"), TOLERANCE)
    }

    @Test
    fun aListAtItsTopShowsNewMail() {
        show()
        val top = topOf("Subject 1")

        messages = listOf(message(0)) + messages
        compose.waitForIdle()

        assertEquals(top, topOf("Subject 0"), TOLERANCE)
    }

    private fun show() {
        compose.show {
            OtusTheme {
                val pages = rememberSaveableStateHolder()
                Box(Modifier.fillMaxSize().background(OtusColors.bgRegular)) {
                    if (listShown) pages.SaveableStateProvider("inbox") { Inbox() } else Text("A mail")
                }
            }
        }
        compose.waitForIdle()
    }

    @Composable
    private fun Inbox() {
        InboxScreen(
            messages,
            status = InboxStatus(connected = true, notice = notice),
            context = inboxContext { nudge = this@InboxNoticeScrollTest.nudge },
        )
    }

    /** Leaves the list for a mail, makes [change] meanwhile, and comes back. */
    private fun returnAfter(change: () -> Unit) {
        listShown = false
        compose.waitForIdle()
        change()
        listShown = true
        compose.waitForIdle()
    }

    private fun scrollTo(index: Int) {
        compose.onNode(hasScrollToIndexAction() and hasAnyDescendant(hasText("Subject 1"))).performScrollToIndex(index)
        compose.waitForIdle()
    }

    private fun topOf(text: String): Float =
        compose
            .onNodeWithText(text)
            .fetchSemanticsNode()
            .boundsInRoot.top

    private companion object {
        const val NOTICE = "Couldn't reach the server. Last updated 17:50."
        const val NUDGE_TITLE = "Travel has no colour yet."
        const val TOLERANCE = 1f

        // A notice's text starts a little above where a row's first line does.
        const val ROW_PADDING = 48f

        val NUDGE = ListNudge("Travel", FolderColor.entries, onPick = {}, onDismiss = {})

        fun message(n: Int) =
            MailMessage(
                "m$n",
                MailSender("Sender $n", "sender$n@example.org"),
                "Subject $n",
                "Body $n",
                ReceivedAt("2026-10-03", "10:30"),
                MailLocation("Inbox", "Work", mailboxRole = MailboxRole.Inbox),
            )
    }
}
