package com.otusfoss.mail

import androidx.compose.foundation.clickable
import androidx.compose.material.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.swipeRight
import com.otusfoss.core.designsystem.shared.feedback.components.ToastState
import com.otusfoss.mail.core.messages.domain.MailMessage
import com.otusfoss.mail.core.messages.domain.OwnAddresses
import com.otusfoss.mail.feature.read.presentation.ReadDisplay
import com.otusfoss.mail.feature.read.presentation.components.NewFolderSheet
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** The Read view with demo mail: pages, lines, the ⋯ menu, images, and quotes. */
@RunWith(RobolectricTestRunner::class)
class ReadViewTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()
    private val fixtures = ReadViewFixtures
    private val writer = RecordingWriter()
    private var unsubscribed = 0
    private val toasts = ToastState()

    private fun show(
        row: MailMessage,
        pages: List<MailMessage> = listOf(row),
        cameFrom: Set<String> = emptySet(),
        newFolder: NewFolderSheet? = null,
        showQuotes: Boolean = false,
        onClose: () -> Unit = {},
    ) {
        val own = OwnAddresses(mapOf("acc" to listOf(fixtures.alex.address)))
        val context =
            fixtures.read(pages, cameFrom, writer, { unsubscribed++ }, newFolder, own, toasts) {
                if (showQuotes) display = quotesShown(display)
            }
        compose.showRead(row, fixtures.actions(), context, cameFrom, onClose = onClose)
    }

    /** [display] with replies showing their quotes, as the "Show quotes" setting does. */
    private fun quotesShown(display: ReadDisplay) = ReadDisplay({ true }, display.today)

    private fun exists(text: String) =
        compose.onAllNodesWithText(text, substring = true).fetchSemanticsNodes().isNotEmpty()

    private fun openMenu() = compose.onNodeWithContentDescription("More actions").performClick()

    private fun showThread() = show(fixtures.threadRow, fixtures.thread, cameFrom = setOf("in"))

    /** Opens the page of [sender] from the list the history line grows. */
    private fun openPage(sender: String) {
        compose.waitForShown("6 of 6 messages").performClick()
        compose.onNode(hasText(sender, substring = true) and isSelectable()).performClick()
    }

    @Test
    fun aThreadOpensOnItsNewestPageAndTheListJumpsToAnOlderOne() {
        showThread()
        compose.waitForShown("6 of 6 messages").assertIsDisplayed()
        compose.screenshot("read/thread_newest")
        compose.shown("6 of 6 messages").performClick()
        assertTrue(exists("You"))
        compose.screenshot("read/thread_list")
        compose.onNode(hasText("Margaret Knuth", substring = true) and isSelectable()).performClick()
        compose.waitForShown("2 of 6 messages").assertIsDisplayed()
        compose.onNodeWithContentDescription("From Margaret Knuth. Show details").assertIsDisplayed()
        compose.waitForNoNode(isSelectable())
    }

    @Test
    fun backClosesTheListBeforeTheMail() {
        var closed = 0
        show(fixtures.threadRow, fixtures.thread, cameFrom = setOf("in"), onClose = { closed++ })
        compose.waitForShown("6 of 6 messages").performClick()
        compose.back()
        assertEquals(0, closed)
        compose.waitForNoNode(isSelectable())
        compose.back()
        assertEquals(1, closed)
    }

    @Test
    fun swipingLeftGoesBackInTimeAndRightReturns() {
        showThread()
        compose.waitForShown("6 of 6 messages")
        compose.onNodeWithText("Let's lock it in", substring = true).performTouchInput { swipeLeft() }
        compose.waitForShown("5 of 6 messages").performTouchInput { swipeRight() }
        compose.waitForShown("6 of 6 messages").assertIsDisplayed()
    }

    @Test
    fun aScrollThatDriftsSidewaysStaysOnThePage() {
        showThread()
        // A thumb that starts slightly sideways, then scrolls down: the old pager took it as a flick.
        compose.onNodeWithText("Let's lock it in", substring = true).performTouchInput {
            val turn = Offset(-60f, -10f)
            val end = Offset(-250f, -500f)
            swipe({ t -> center + if (t < 30) turn * (t / 30f) else turn + (end - turn) * ((t - 30) / 120f) }, 150)
        }
        compose.waitForShown("6 of 6 messages").assertIsDisplayed()
    }

    @Test
    fun manyMessagesKeepThePositionExact() {
        val pages = List(24) { i -> fixtures.thread[i % fixtures.thread.size].copy(id = "p$i", emailId = "p$i") }
        show(fixtures.threadRow, pages)
        compose.waitForShown("24 of 24 messages").assertIsDisplayed()
        compose.screenshot("read/thread_many")
    }

    @Test
    fun aSingleMailWithNothingToAddHasNoLine() {
        val alone = fixtures.invoice.copy(location = fixtures.invoice.location.copy(mailboxIds = setOf("cl")))
        show(alone, cameFrom = setOf("cl"))
        compose.onNodeWithText("Hi Alex", substring = true).assertIsDisplayed()
        assertTrue(!exists("Also in"))
        assertTrue(
            compose.onAllNodes(hasText("1 of", substring = true)).fetchSemanticsNodes().isEmpty(),
        )
    }

    @Test
    fun aSingleMailInAnotherFolderSaysWhereAndItsSheetAppliesTicks() {
        show(fixtures.invoice, cameFrom = setOf("cl"))
        compose.onNodeWithText("Also in Invoices").assertIsDisplayed()
        compose.screenshot("read/also_in")
        compose.onNodeWithText("Also in Invoices").performClick()
        compose.onNode(hasText("Freelancing") and hasClickAction()).performClick()
        compose.onNode(hasContentDescription("Done") and hasClickAction()).performClick()
        // The edit saves on the main thread, which the idle wait runs.
        compose.waitForIdle()
        val after = checkNotNull(writer.refiled).getValue(fixtures.invoice.emailId)
        assertEquals("Freelancing is added, nothing removed", setOf("fr"), after - fixtures.invoice.location.mailboxIds)
        assertTrue(after.containsAll(fixtures.invoice.location.mailboxIds))
    }

    @Test
    fun theFoldersSheetStartsANewFolderAndComesBackAfterIt() {
        show(
            fixtures.invoice,
            cameFrom = setOf("cl"),
            newFolder =
                NewFolderSheet { accountId, onDismiss ->
                    Text("Naming a folder in $accountId", Modifier.clickable(onClick = onDismiss))
                },
        )
        compose.onNodeWithText("Also in Invoices").performClick()
        compose.onNodeWithContentDescription("New folder").performClick()
        compose.onNodeWithText("Naming a folder in acc").performClick()
        assertTrue(exists("Folders"))
    }

    @Test
    fun theMenuActsOnThePageThenTheSenderThenTheConversation() {
        showThread()
        compose.waitForShown("6 of 6 messages")
        openMenu()
        listOf(
            "Reply",
            "Forward",
            "Mark unread",
            "Grace Hopper",
            "Block sender",
            "Whole conversation",
            "Mute conversation",
        ).forEach { assertTrue(it, exists(it)) }
        compose.screenshot("read/menu")
    }

    @Test
    fun aNewsletterOffersUnsubscribeAndConfirmsInPlace() {
        show(fixtures.digest)
        compose.waitFor { exists("Images blocked for privacy") && exists("Sentry weekly digest") }
        compose.screenshot("read/newsletter")
        compose.onNode(hasText("Unsubscribe") and hasClickAction()).performClick()
        compose.onNode(hasText("Archive 23") and hasClickAction()).assertIsDisplayed()
        assertTrue(!exists("Sentry weekly digest"))
        compose.screenshot("read/newsletter_unsubscribed")
        compose.onNode(hasText("Show") and hasClickAction()).performClick()
        compose.onNodeWithText("Images shown").assertIsDisplayed()
        // The banner's Show is the user's choice already, so it does not ask again in a toast.
        assertTrue(toasts.messages.none { it.text == "Images blocked" })
        compose.screenshot("read/images_shown")
        compose.passDoubleTap()
        compose.onNode(hasText("Hide") and hasClickAction()).performClick()
        compose.onNodeWithText("Images blocked for privacy").assertIsDisplayed()
    }

    @Test
    fun theFilesLineOpensIntoTheFiles() {
        showThread()
        compose.waitForShown("3 attachments")
        assertTrue(!exists("whiteboard.jpg"))
        compose.shown("3 attachments").performClick()
        compose.onNodeWithText("whiteboard.jpg").assertIsDisplayed()
        compose.screenshot("read/attachments")
        compose.shown("3 attachments").performClick()
        compose.onNodeWithText("whiteboard.jpg").assertDoesNotExist()
    }

    @Test
    fun theSenderPillShowsTheFullRecord() {
        showThread()
        compose.onNodeWithContentDescription("From Grace Hopper. Show details").performClick()
        compose.onNodeWithText("Oct 12, 2026, 09:14").assertIsDisplayed()
        compose.onNodeWithText("Folders").assertIsDisplayed()
        compose.screenshot("read/sender_details")
    }

    @Test
    fun aReplyInAThreadLeavesOutWhatItQuotes() {
        showThread()
        openPage("Katherine Johnson")
        compose.onNodeWithContentDescription("From Katherine Johnson. Show details").assertIsDisplayed()
        compose.onNodeWithText("Show quoted text").assertDoesNotExist()
    }

    @Test
    fun aQuotedReplyFoldsItsQuoteWhenQuotesAreShown() {
        show(fixtures.threadRow, fixtures.thread, cameFrom = setOf("in"), showQuotes = true)
        openPage("Katherine Johnson")
        compose.onNodeWithText("Show quoted text").assertIsDisplayed()
        compose.screenshot("read/quoted")
        compose.onNodeWithText("Show quoted text").performClick()
        compose.onNodeWithText("Hide quoted text").assertIsDisplayed()
    }
}
