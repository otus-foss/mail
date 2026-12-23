package com.otusfoss.mail

import androidx.compose.material.ProvideTextStyle
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.otusfoss.core.designsystem.theme.OtusTheme
import com.otusfoss.core.designsystem.theme.typography.panelTextStyle
import com.otusfoss.mail.core.mailbox.MailboxRole
import com.otusfoss.mail.core.messages.domain.MailMessage
import com.otusfoss.mail.core.messages.domain.OwnAddresses
import com.otusfoss.mail.core.messages.presentation.MoveTarget
import com.otusfoss.mail.feature.read.presentation.screens.MessageScreen
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** The Read view's panel pulled down: the quick view with Move to, then every detail. */
@RunWith(RobolectricTestRunner::class)
class ReadQuickViewTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()
    private val fixtures = ReadViewFixtures
    private val targets =
        listOf(
            MoveTarget("in", listOf("Inbox"), MailboxRole.Inbox),
            MoveTarget("ar", listOf("Archive"), MailboxRole.Archive),
            MoveTarget("tr", listOf("Trash"), MailboxRole.Trash),
            MoveTarget("pr", listOf("Projects"), own = true),
        )

    private fun showThread(row: MailMessage = fixtures.threadRow) {
        val context =
            fixtures.read(
                fixtures.thread,
                setOf("in"),
                own = OwnAddresses(mapOf("acc" to listOf(fixtures.alex.address))),
            )
        compose.showRead(row, fixtures.actions(targets = targets), context, cameFrom = setOf("in"))
    }

    private fun pull(distance: Dp) {
        compose.onRoot().performTouchInput {
            val start = Offset(centerX, PANEL_GRIP.toPx())
            swipe(start, start + Offset(0f, distance.toPx() + viewConfiguration.touchSlop), PULL_MILLIS)
        }
        compose.waitForIdle()
    }

    private fun exists(text: String) =
        compose.onAllNodesWithText(text, substring = true).fetchSemanticsNodes().isNotEmpty()

    @Test
    fun pullingDownShowsTheQuickViewThenEveryDetail() {
        showThread()
        compose.waitFor { exists("Let's lock it in") }
        compose.screenshot("read/quick_view_regular")
        pull(QUICK_PULL)
        compose.screenshot("read/quick_view_quick")
        compose.onNodeWithText("Archive").assertIsDisplayed()
        compose.onNodeWithContentDescription("All folders").assertIsDisplayed()
        pull(DETAILS_PULL)
        compose.onNodeWithText("Show original").assertIsDisplayed()
        compose.screenshot("read/quick_view_details")
    }

    @Test
    fun allFoldersOpensTheMoveSheet() {
        showThread()
        compose.waitFor { exists("Let's lock it in") }
        pull(QUICK_PULL)
        compose.onNodeWithContentDescription("All folders").performClick()
        compose.waitFor { exists("Projects") && !exists("Show original") }
        compose.onNodeWithText("This message has no headers", substring = true).assertDoesNotExist()
        compose.screenshot("read/quick_view_move_sheet")
    }

    /** Moving it would leave its send running, so it would go out from another folder. */
    @Test
    fun scheduledMailOffersNoFolderToMoveTo() {
        val row = fixtures.threadRow
        showThread(row.copy(location = row.location.copy(mailboxRole = MailboxRole.Scheduled)))
        compose.waitFor { exists("Let's lock it in") }
        pull(QUICK_PULL)
        compose.onNodeWithText("From").assertIsDisplayed()
        compose.onNodeWithText("Archive").assertDoesNotExist()
        compose.onNodeWithContentDescription("All folders").assertDoesNotExist()
        compose.screenshot("read/quick_view_scheduled")
    }

    private companion object {
        const val PULL_MILLIS = 600L
        val PANEL_GRIP = 60.dp
        val QUICK_PULL = 260.dp
        val DETAILS_PULL = 500.dp
    }
}
