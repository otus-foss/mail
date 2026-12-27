package com.otusfoss.mail

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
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
import com.otusfoss.core.designsystem.theme.colors.ThemeBase
import com.otusfoss.mail.core.mailbox.MailboxRole
import com.otusfoss.mail.core.messages.domain.MailMessage
import com.otusfoss.mail.core.messages.domain.OwnAddresses
import com.otusfoss.mail.core.messages.presentation.MoveTarget
import com.otusfoss.mail.feature.read.presentation.ReadFolders
import com.otusfoss.mail.feature.read.presentation.components.NewFolderSheet
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** The Read view's panel pulled down: who the mail is from and to and its folders, then everything else. */
@RunWith(RobolectricTestRunner::class)
class ReadQuickViewTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()
    private val fixtures = ReadViewFixtures
    private val targets =
        listOf(
            MoveTarget("in", listOf("Inbox"), MailboxRole.Inbox),
            MoveTarget("ar", listOf("Archive"), MailboxRole.Archive),
            MoveTarget("tr", listOf("Trash"), MailboxRole.Trash),
        )

    private fun showThread(
        row: MailMessage = fixtures.threadRow,
        oneFolderEach: Boolean = false,
        theme: ThemeBase = ThemeBase.Otus,
    ) {
        val context =
            fixtures.read(
                fixtures.thread,
                own = OwnAddresses(mapOf("acc" to listOf(fixtures.alex.address))),
            ) {
                folders =
                    ReadFolders({ fixtures.folders }, NewFolderSheet { _, _ -> }, { oneFolderEach })
            }
        compose.showRead(row, fixtures.actions(targets = targets), context, palette(theme))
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
    fun pullingDownShowsThePeopleAndFoldersThenEverythingElse() {
        showThread()
        compose.waitFor { exists("Let's lock it in") }
        compose.screenshot("read/quick_view_regular")
        pull(QUICK_PULL)
        compose.screenshot("read/quick_view_quick")
        compose.onNodeWithText("Oct 12, 2026, 09:14").assertIsDisplayed()
        compose.onNodeWithContentDescription("Add to a folder").assertIsDisplayed()
        pull(DETAILS_PULL)
        compose.onNodeWithText("Show original").assertIsDisplayed()
        compose.screenshot("read/quick_view_details")
    }

    @Test
    fun thePanelInLight() {
        showThread(theme = ThemeBase.Light)
        compose.waitFor { exists("Let's lock it in") }
        pull(QUICK_PULL)
        compose.screenshot("read/quick_view_quick_light")
    }

    @Test
    fun theAddButtonOpensTheFolders() {
        showThread()
        compose.waitFor { exists("Let's lock it in") }
        pull(QUICK_PULL)
        compose.onNodeWithContentDescription("Add to a folder").performClick()
        compose.onNodeWithContentDescription("New folder").assertIsDisplayed()
    }

    @Test
    fun aServerWithOneFolderPerMailOffersNoAddButtonAndItsFolderOpensMoveTo() {
        showThread(oneFolderEach = true)
        compose.waitFor { exists("Let's lock it in") }
        pull(QUICK_PULL)
        compose.onNodeWithText("Inbox").assertIsDisplayed()
        compose.onNodeWithContentDescription("Add to a folder").assertDoesNotExist()
        compose.screenshot("read/quick_view_one_folder")
        compose.onNode(hasText("Inbox") and hasClickAction()).performClick()
        compose.onNodeWithText("Move to").assertIsDisplayed()
    }

    /** Another folder would leave its send running, so it would go out from there. */
    @Test
    fun scheduledMailOffersNoFolderToChange() {
        val row = fixtures.threadRow
        showThread(row.copy(location = row.location.copy(mailboxRole = MailboxRole.Scheduled)))
        compose.waitFor { exists("Let's lock it in") }
        pull(QUICK_PULL)
        compose.onNodeWithText("From").assertIsDisplayed()
        compose.onNodeWithContentDescription("Add to a folder").assertDoesNotExist()
        compose.onNode(hasText("Inbox") and hasClickAction()).assertDoesNotExist()
    }

    private companion object {
        const val PULL_MILLIS = 600L
        val PANEL_GRIP = 60.dp
        val QUICK_PULL = 260.dp
        val DETAILS_PULL = 500.dp
    }
}
