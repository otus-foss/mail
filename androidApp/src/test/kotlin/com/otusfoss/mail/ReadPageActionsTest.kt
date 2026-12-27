package com.otusfoss.mail

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material.ProvideTextStyle
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasClickAction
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
import com.otusfoss.mail.core.categories.domain.InboxCategories
import com.otusfoss.mail.core.mailbox.MailboxRole
import com.otusfoss.mail.core.messages.domain.MailMessage
import com.otusfoss.mail.core.messages.domain.MessageFlag
import com.otusfoss.mail.core.messages.domain.OwnAddresses
import com.otusfoss.mail.core.messages.domain.Unsubscribe
import com.otusfoss.mail.core.messages.presentation.MoveTarget
import com.otusfoss.mail.core.newsletters.domain.SubscriptionKey
import com.otusfoss.mail.core.newsletters.domain.Unsubscriptions
import com.otusfoss.mail.feature.read.presentation.CopiedCodes
import com.otusfoss.mail.feature.read.presentation.ReadCategories
import com.otusfoss.mail.feature.read.presentation.ReadEffects
import com.otusfoss.mail.feature.read.presentation.ReadServices
import com.otusfoss.mail.feature.read.presentation.screens.MessageScreen
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.GraphicsMode

/**
 * What the Read view's page entries and its folders send: one email at a time, the whole conversation's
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
    private val archived = mutableListOf<String>()
    private val categorized = mutableListOf<String>()

    private fun show(
        row: MailMessage,
        pages: List<MailMessage> = listOf(row),
        older: Int = OLDER,
        reminders: ScreenReminders? = null,
    ) {
        // Work that waits for a toast runs at once, so the test sees when it was sent.
        val context =
            fixtures.read(
                pages,
                writer,
                { unsubscribed++ },
                own = OWN,
                toasts = toasts,
                older = older,
                archived = archived,
            ) {
                effects = ReadEffects(toasts, { work -> runBlocking { work() } }, CopiedCodes(), left)
                services = categorizing(services)
            }
        val actions =
            reminders?.actions
                ?: fixtures.actions(targets = listOf(MoveTarget("tr", listOf("Trash"), MailboxRole.Trash)))
        compose.show {
            OtusTheme {
                ProvideTextStyle(panelTextStyle()) {
                    Box(Modifier.fillMaxSize()) {
                        MessageScreen(row, actions, context, onClose = {})
                        ToastHost(toasts, Modifier.align(Alignment.BottomCenter))
                    }
                }
            }
        }
        compose.waitForIdle()
    }

    /** [services] with the Inbox's categories on, which the category sheet needs. */
    private fun categorizing(services: ReadServices) =
        ReadServices(
            services.newsletters,
            services.headers,
            services.edits,
            services.person,
            services.files,
            ReadCategories({ InboxCategories(enabled = true) }) { sender, _ -> categorized += sender },
            services.sender,
        )

    /** Opens the page of [sender] from the list the word grows. */
    private fun openPage(sender: String) {
        show(fixtures.threadRow, fixtures.thread)
        compose.waitForShown("6 messages").performClick()
        compose.onNode(hasText(sender, substring = true) and isSelectable()).performClick()
    }

    private fun menu(entry: String) {
        compose.onNodeWithContentDescription("More actions").performClick()
        compose.onNodeWithText(entry).performScrollTo().performClick()
    }

    @Test
    fun marksOnAnOlderPageGoToItsOwnEmailOnly() {
        openPage("Radia Perlman")
        compose.waitForShown("4 of 6")
        menu("Mark unread")
        menu("Flag")
        compose.waitForIdle()
        assertEquals(listOf("r" to MessageFlag.Read, "r" to MessageFlag.Flagged), writer.marks)
    }

    @Test
    fun categorizeSenderOnAnOlderPageActsOnThatPagesSender() {
        openPage("Radia Perlman")
        compose.waitForShown("4 of 6")
        menu("Categorize sender")
        compose.onNodeWithText("Mail from Radia Perlman").assertIsDisplayed()
        compose.onNode(hasText("Newsletters", substring = true) and hasClickAction()).performScrollTo().performClick()
        compose.waitForIdle()
        assertEquals(listOf(fixtures.radia.address), categorized)
    }

    @Test
    fun remindMeOnAnOlderPageNamesThatPagesMail() {
        val reminders = ScreenReminders()
        show(fixtures.threadRow, fixtures.thread, reminders = reminders)
        compose.waitForShown("6 messages").performClick()
        compose.onNode(hasText("Radia Perlman", substring = true) and isSelectable()).performClick()
        compose.waitForShown("4 of 6")
        menu("Remind me")
        assertEquals(listOf("r"), reminders.asked)
    }

    @Test
    fun deletingAnOlderPageTrashesOnlyItsEmailAndUndoBringsItBack() {
        openPage("Margaret Knuth")
        compose.waitForShown("2 of 6")
        menu("Delete this message")
        // The toast closes on its timer, which an idle wait would run out.
        compose.mainClock.autoAdvance = false
        compose.mainClock.advanceTimeBy(FRAME)
        compose.onAllNodesWithText("1 of 5").onFirst().assertExists()
        compose.onNode(hasText("Undo") and hasClickAction()).performClick()
        compose.mainClock.autoAdvance = true
        compose.waitForIdle()
        assertEquals(listOf("m"), writer.moved)
        compose.waitForText(" of 6")
    }

    @Test
    fun theFoldersSheetChangesEveryEmailOfTheConversation() {
        show(fixtures.threadRow, fixtures.thread)
        compose.onNodeWithContentDescription("From Grace Hopper. Show details").performClick()
        compose.onNode(hasText("Invoices", substring = true) and hasClickAction()).performClick()
        compose.onNode(hasText("Inbox") and isToggleable()).performClick()
        compose.onNodeWithText("Each mail needs a folder").assertIsDisplayed()
        compose.onNode(hasText("Done") and hasClickAction()).assertIsNotEnabled()
        compose.onNode(hasText("Inbox") and isToggleable()).performClick()
        compose.onNode(hasText("Clients") and hasClickAction()).performScrollTo().performClick()
        compose.onNode(hasText("Done") and hasClickAction()).performClick()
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
        show(fixtures.digest)
        unsubscribe()
        assertEquals(0, unsubscribed)
        letTheToastClose()
        assertEquals(1, unsubscribed)
    }

    @Test
    fun aOneClickListWaitsForItsToastInsteadOfOpeningItsPage() {
        compose.mainClock.autoAdvance = false
        show(fixtures.oneClickDigest)
        unsubscribe()
        assertEquals(0, unsubscribed)
        letTheToastClose()
        assertEquals(1, unsubscribed)
    }

    @Test
    fun undoKeepsTheSubscription() {
        compose.mainClock.autoAdvance = false
        show(fixtures.digest)
        unsubscribe()
        compose.onNode(hasText("Undo") and hasClickAction()).performClick()
        letTheToastClose()
        assertEquals(0, unsubscribed)
        openMenu()
        compose.onNodeWithText("Unsubscribe").assertExists()
    }

    @Test
    fun aLeftListOffersToArchiveItsOlderMail() {
        compose.mainClock.autoAdvance = false
        show(fixtures.digest)
        unsubscribe()
        compose.mainClock.advanceTimeUntil(TOAST_GONE) { toasts.messages.any { it.action?.label == "Archive $OLDER" } }
        compose.mainClock.advanceTimeBy(SETTLED)
        compose.onNode(hasText("Archive $OLDER") and hasClickAction()).performClick()
        compose.mainClock.advanceTimeBy(SETTLED)
        compose.onNodeWithText("Archived").assertIsDisplayed()
        assertTrue("Undo is still possible", archived.isEmpty())
        letTheToastClose()
        assertEquals(OLDER, archived.size)
    }

    @Test
    fun aListWithNothingOlderOffersNothingToArchive() {
        compose.mainClock.autoAdvance = false
        show(fixtures.digest, older = 0)
        unsubscribe()
        letTheToastClose()
        assertEquals(1, unsubscribed)
        assertTrue(toasts.messages.isEmpty())
    }

    @Test
    fun aListLeftOnTheSubscriptionsPageOffersNoSecondUnsubscribe() {
        val key = SubscriptionKey.of(fixtures.digest, Unsubscribe())
        left.requesting(key)
        left.confirmed(key)
        show(fixtures.digest)
        openMenu()
        compose.onNodeWithText("Block sender").assertExists()
        compose.onNodeWithText("Unsubscribe").assertDoesNotExist()
    }

    private fun openMenu() {
        compose.onNodeWithContentDescription("More actions").performClick()
        compose.mainClock.advanceTimeBy(SETTLED)
    }

    private fun unsubscribe() {
        // The entry needs the body, which says how to leave the list.
        compose.mainClock.advanceTimeBy(SETTLED)
        openMenu()
        compose.onNodeWithText("Unsubscribe").performScrollTo()
        compose.mainClock.advanceTimeBy(SETTLED)
        compose.onNodeWithText("Unsubscribe").performClick()
        compose.mainClock.advanceTimeBy(SETTLED)
        compose.onNodeWithText("Unsubscribed").assertIsDisplayed()
    }

    private fun letTheToastClose() {
        compose.mainClock.advanceTimeBy(TOAST_GONE)
        compose.waitForIdle()
    }

    private companion object {
        const val FRAME = 100L
        const val SETTLED = 1_000L
        const val OLDER = 23
        const val TOAST_GONE = 20_000L
        val OWN = OwnAddresses(mapOf("acc" to listOf(ReadViewFixtures.alex.address)))
    }
}
