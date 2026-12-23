package com.otusfoss.mail

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material.ProvideTextStyle
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.otusfoss.core.designsystem.shared.feedback.components.ToastHost
import com.otusfoss.core.designsystem.shared.feedback.components.ToastState
import com.otusfoss.core.designsystem.theme.OtusTheme
import com.otusfoss.core.designsystem.theme.typography.panelTextStyle
import com.otusfoss.mail.core.mailbox.MailboxRole
import com.otusfoss.mail.core.messages.domain.MailMessage
import com.otusfoss.mail.core.messages.domain.MessageFlag
import com.otusfoss.mail.core.messages.domain.OwnAddresses
import com.otusfoss.mail.core.messages.domain.Unsubscribe
import com.otusfoss.mail.core.messages.presentation.MoveTarget
import com.otusfoss.mail.core.newsletters.domain.SubscriptionKey
import com.otusfoss.mail.core.newsletters.domain.Unsubscriptions
import com.otusfoss.mail.feature.read.presentation.ArchivedNewsletters
import com.otusfoss.mail.feature.read.presentation.ReadContext
import com.otusfoss.mail.feature.read.presentation.ReadEffects
import com.otusfoss.mail.feature.read.presentation.screens.MessageScreen
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.GraphicsMode

/**
 * What the Read view's page entries and strips send: one email at a time, the whole conversation's
 * folders together, and an unsubscribe only once its toast closes.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.LEGACY)
class ReadPageActionsTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()
    private val fixtures = ReadViewFixtures
    private val writer = RecordingWriter()
    private val toasts = ToastState()
    private val left = Unsubscriptions()
    private var unsubscribed = 0

    private fun show(
        row: MailMessage,
        pages: List<MailMessage>,
    ) {
        // Work that waits for a toast runs at once, so the test sees when it was sent.
        val context =
            fixtures.read(
                pages,
                setOf("in"),
                writer,
                { unsubscribed++ },
                own = OWN,
                toasts = toasts,
            ) {
                effects = ReadEffects(toasts, { work -> runBlocking { work() } }, ArchivedNewsletters(), left)
            }
        val actions = fixtures.actions(targets = listOf(MoveTarget("tr", listOf("Trash"), MailboxRole.Trash)))
        compose.show {
            OtusTheme {
                ProvideTextStyle(panelTextStyle()) {
                    Box(Modifier.fillMaxSize()) {
                        MessageScreen(row, actions, null, context, setOf("in"), onClose = {})
                        ToastHost(toasts, Modifier.align(Alignment.BottomCenter))
                    }
                }
            }
        }
        compose.waitForIdle()
    }

    /** Opens the page of [sender] from the list the history line grows. */
    private fun openPage(sender: String) {
        show(fixtures.threadRow, fixtures.thread)
        compose.waitForShown("6 of 6 messages").performClick()
        compose.onNode(hasText(sender, substring = true) and isSelectable()).performClick()
    }

    private fun menu(entry: String) {
        compose.onNodeWithContentDescription("More actions").performClick()
        compose.onNodeWithText(entry).performScrollTo().performClick()
    }

    @Test
    fun marksOnAnOlderPageGoToItsOwnEmailOnly() {
        openPage("Radia Perlman")
        compose.waitForShown("4 of 6 messages")
        menu("Mark unread")
        menu("Flag")
        compose.waitForIdle()
        assertEquals(listOf("r" to MessageFlag.Read, "r" to MessageFlag.Flagged), writer.marks)
    }

    @Test
    fun deletingAnOlderPageTrashesOnlyItsEmailAndUndoBringsItBack() {
        openPage("Margaret Knuth")
        compose.waitForShown("2 of 6 messages")
        menu("Delete this message")
        // The toast closes on its timer, which an idle wait would run out.
        compose.mainClock.autoAdvance = false
        compose.mainClock.advanceTimeBy(FRAME)
        compose.onAllNodesWithText("1 of 5 messages").onFirst().assertExists()
        compose.onNode(hasText("Undo") and hasClickAction()).performClick()
        compose.mainClock.autoAdvance = true
        compose.waitForIdle()
        assertEquals(listOf("m"), writer.moved)
        compose.waitForText(" of 6 messages")
    }

    @Test
    fun theFoldersSheetChangesEveryEmailOfTheConversation() {
        show(fixtures.threadRow, fixtures.thread)
        compose.waitForShown("also in Invoices")
        compose.onNodeWithContentDescription("From Grace Hopper. Show details").performClick()
        compose.onNode(hasText("Invoices", substring = true) and hasClickAction()).performClick()
        compose.onNode(hasText("Inbox") and isToggleable()).performClick()
        compose.onNodeWithText("Each mail needs a folder").assertIsDisplayed()
        compose.onNode(hasContentDescription("Done") and hasClickAction()).assertIsNotEnabled()
        compose.onNode(hasText("Inbox") and isToggleable()).performClick()
        compose.onNode(hasText("Clients") and hasClickAction()).performScrollTo().performClick()
        compose.onNode(hasContentDescription("Done") and hasClickAction()).performClick()
        // The edit saves on the main thread, which the idle wait runs.
        compose.waitForIdle()
        val after = checkNotNull(writer.refiled)
        assertEquals(fixtures.thread.map { it.emailId }.toSet(), after.keys)
        assertEquals(setOf("in", "fi", "cl"), after.getValue("g"))
        assertEquals(setOf("in", "cl"), after.getValue("k"))
    }

    @Test
    fun anUnsubscribeIsSentOnlyOnceItsToastCloses() {
        compose.mainClock.autoAdvance = false
        show(fixtures.digest, listOf(fixtures.digest))
        unsubscribe()
        assertEquals(0, unsubscribed)
        compose.mainClock.advanceTimeBy(TOAST_GONE)
        compose.waitForIdle()
        assertEquals(1, unsubscribed)
    }

    @Test
    fun aOneClickListWaitsForItsToastInsteadOfOpeningItsPage() {
        compose.mainClock.autoAdvance = false
        show(fixtures.oneClickDigest, listOf(fixtures.oneClickDigest))
        unsubscribe()
        assertEquals(0, unsubscribed)
        compose.mainClock.advanceTimeBy(TOAST_GONE)
        compose.waitForIdle()
        assertEquals(1, unsubscribed)
    }

    @Test
    fun undoKeepsTheSubscription() {
        compose.mainClock.autoAdvance = false
        show(fixtures.digest, listOf(fixtures.digest))
        unsubscribe()
        compose.onNode(hasText("Undo") and hasClickAction()).performClick()
        compose.mainClock.advanceTimeBy(TOAST_GONE)
        compose.waitForIdle()
        assertEquals(0, unsubscribed)
        compose.onNode(hasText("Unsubscribe") and hasClickAction()).assertIsDisplayed()
    }

    @Test
    fun aListLeftOnTheSubscriptionsPageOffersNoSecondUnsubscribe() {
        left.confirmed(SubscriptionKey.of(fixtures.digest, Unsubscribe()))
        show(fixtures.digest, listOf(fixtures.digest))
        compose.waitForNode(hasText("Archive", substring = true) and hasClickAction())
        compose.onNode(hasText("Unsubscribe") and hasClickAction()).assertDoesNotExist()
    }

    private fun unsubscribe() {
        compose.mainClock.advanceTimeUntil(WAIT_MILLIS) {
            compose.onAllNodes(hasText("Unsubscribe") and hasClickAction()).fetchSemanticsNodes().isNotEmpty()
        }
        // A tap lands only once the line has opened its room.
        compose.mainClock.advanceTimeBy(LINE_OPEN)
        compose.onNode(hasText("Unsubscribe") and hasClickAction()).performClick()
        compose.mainClock.advanceTimeBy(FRAME)
        // Both the line and the toast say so.
        compose.onAllNodesWithText("Unsubscribed").onFirst().assertIsDisplayed()
    }

    private companion object {
        const val FRAME = 100L
        const val LINE_OPEN = 1_000L
        const val TOAST_GONE = 20_000L
        val OWN = OwnAddresses(mapOf("acc" to listOf(ReadViewFixtures.alex.address)))
    }
}
