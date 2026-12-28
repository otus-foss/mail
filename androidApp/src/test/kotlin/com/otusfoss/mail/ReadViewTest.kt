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
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.swipeRight
import com.otusfoss.core.designsystem.shared.feedback.components.ToastState
import com.otusfoss.core.designsystem.theme.colors.ThemeBase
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
import org.robolectric.annotation.Config

/** The Read view with demo mail: pages, words, the ⋯ menu, images, and quotes. */
@RunWith(RobolectricTestRunner::class)
@Config(shadows = [PaintedWebView::class])
class ReadViewTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()
    private val fixtures = ReadViewFixtures
    private val writer = RecordingWriter()
    private var unsubscribed = 0
    private val toasts = ToastState()

    private fun show(
        row: MailMessage,
        pages: List<MailMessage> = listOf(row),
        newFolder: NewFolderSheet? = null,
        showQuotes: Boolean = false,
        theme: ThemeBase = ThemeBase.Otus,
        onClose: () -> Unit = {},
    ) {
        val own = OwnAddresses(mapOf("acc" to listOf(fixtures.alex.address)))
        val context =
            fixtures.read(pages, writer, { unsubscribed++ }, newFolder, own, toasts) {
                if (showQuotes) display = quotesShown(display)
            }
        compose.showRead(row, fixtures.actions(), context, palette(theme), onClose)
    }

    /** [display] with replies showing their quotes, as the "Show quotes" setting does. */
    private fun quotesShown(display: ReadDisplay) = ReadDisplay({ true }, display.today)

    private fun exists(text: String) =
        compose.onAllNodesWithText(text, substring = true).fetchSemanticsNodes().isNotEmpty()

    private fun openMenu() = compose.onNodeWithContentDescription("More actions").performClick()

    /** Opens the folders sheet from the panel. */
    private fun openFolders() {
        compose.onNodeWithContentDescription("From Ada Lovelace. Show details").performClick()
        compose.onNode(hasText("Invoices", substring = true) and hasClickAction()).performClick()
    }

    private fun showThread() = show(fixtures.threadRow, fixtures.thread)

    /** Opens the page of [sender] from the list the word grows. */
    private fun openPage(sender: String) {
        compose.waitForShown("6 messages").performClick()
        compose.onNode(hasText(sender, substring = true) and isSelectable()).performClick()
    }

    @Test
    fun aThreadOpensOnItsNewestPageAndTheListJumpsToAnOlderOne() {
        showThread()
        compose.waitForShown("6 messages").assertIsDisplayed()
        compose.screenshot("read/thread_newest")
        compose.shown("6 messages").performClick()
        assertTrue(exists("You"))
        compose.screenshot("read/thread_list")
        compose.onNode(hasText("Margaret Knuth", substring = true) and isSelectable()).performClick()
        compose.waitForShown("2 of 6").assertIsDisplayed()
        // Screen readers hear whose message it is, where it stands, and when it came.
        compose
            .onAllNodes(hasContentDescription("Margaret Knuth, message 2 of 6, ", substring = true))
            .onFirst()
            .assertExists()
        compose.onNodeWithContentDescription("From Margaret Knuth. Show details").assertIsDisplayed()
        compose.waitForNoNode(isSelectable())
    }

    @Test
    fun backClosesTheListBeforeTheMail() {
        var closed = 0
        show(fixtures.threadRow, fixtures.thread, onClose = { closed++ })
        compose.waitForShown("6 messages").performClick()
        compose.back()
        assertEquals(0, closed)
        compose.waitForNoNode(isSelectable())
        compose.back()
        assertEquals(1, closed)
    }

    @Test
    fun swipingLeftGoesBackInTimeAndRightReturns() {
        showThread()
        compose.waitForShown("6 messages")
        compose.onNodeWithText("Let's lock it in", substring = true).performTouchInput { swipeLeft() }
        compose.waitForShown("5 of 6")
        compose.onNodeWithText("Can we meet Thursday", substring = true).performTouchInput { swipeRight() }
        compose.waitForShown("6 messages").assertIsDisplayed()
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
        compose.waitForShown("6 messages").assertIsDisplayed()
    }

    @Test
    fun manyMessagesKeepThePositionExact() {
        val pages = List(24) { i -> fixtures.thread[i % fixtures.thread.size].copy(id = "p$i", emailId = "p$i") }
        show(fixtures.threadRow, pages)
        compose.waitForShown("24 messages").assertIsDisplayed()
        compose.screenshot("read/thread_many")
    }

    @Test
    fun aSingleMailWithNothingToAddHasNoWords() {
        show(fixtures.invoice)
        compose.onNodeWithText("Hi Alex", substring = true).assertIsDisplayed()
        assertTrue("Its other folder is in the panel", !exists("Invoices"))
        assertTrue(!exists("message"))
        compose.screenshot("read/plain")
    }

    @Test
    fun theFoldersSheetOfASingleMailAppliesTicks() {
        show(fixtures.invoice)
        openFolders()
        compose.onNode(hasText("Freelancing") and hasClickAction()).performClick()
        compose.onNode(hasText("Done") and hasClickAction()).performClick()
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
            newFolder =
                NewFolderSheet { accountId, onDismiss ->
                    Text("Naming a folder in $accountId", Modifier.clickable(onClick = onDismiss))
                },
        )
        openFolders()
        compose.onNodeWithContentDescription("New folder").performClick()
        compose.onNodeWithText("Naming a folder in acc").performClick()
        assertTrue(exists("Folders"))
    }

    @Test
    fun theMenuActsOnThePageThenTheSenderThenTheConversation() {
        showThread()
        compose.waitForShown("6 messages")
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
    fun theMenuInLight() {
        show(fixtures.threadRow, fixtures.thread, theme = ThemeBase.Light)
        compose.waitForShown("6 messages")
        openMenu()
        compose.screenshot("read/menu_light")
    }

    @Test
    fun aNewsletterShowsItsImagesFromTheWordAndHidesThemFromTheMenu() {
        show(fixtures.digest)
        compose.waitForShown("Show images")
        compose.screenshot("read/newsletter")
        compose.shown("Show images").performClick()
        compose.waitForNoNode(hasText("Show images"))
        // The word is the user's choice already, so it does not ask again in a toast.
        assertTrue(toasts.messages.none { it.text == "Images blocked" })
        compose.screenshot("read/images_shown")
        openMenu()
        compose.onNodeWithText("Hide images").performScrollTo().performClick()
        compose.waitForShown("Show images").assertIsDisplayed()
    }

    @Test
    fun aNewslettersMenuUnsubscribesUnderTheSender() {
        show(fixtures.digest)
        compose.waitForShown("Show images")
        openMenu()
        compose.onNodeWithText("Unsubscribe").performScrollTo().assertIsDisplayed()
        assertTrue(exists("Sentry weekly digest"))
        compose.screenshot("read/newsletter_menu")
    }

    @Test
    fun theFilesWordOpensTheFiles() {
        showThread()
        compose.waitForShown("3 files")
        assertTrue(!exists("whiteboard.jpg"))
        compose.shown("3 files").performClick()
        compose.onNodeWithText("whiteboard.jpg").assertIsDisplayed()
        compose.screenshot("read/attachments")
        compose.shown("3 files").performClick()
        compose.onNodeWithText("whiteboard.jpg").assertDoesNotExist()
    }

    @Test
    fun theSenderPillShowsTheFullRecord() {
        showThread()
        compose.onNodeWithContentDescription("From Grace Hopper. Show details").performClick()
        compose.onNodeWithText("Oct 12, 2026, 09:14").assertIsDisplayed()
        compose.onNodeWithText("Reply-to").assertDoesNotExist()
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
        show(fixtures.threadRow, fixtures.thread, showQuotes = true)
        openPage("Katherine Johnson")
        compose.onNodeWithText("Show quoted text").assertIsDisplayed()
        compose.screenshot("read/quoted")
        compose.onNodeWithText("Show quoted text").performClick()
        compose.onNodeWithText("Hide quoted text").assertIsDisplayed()
    }

    @Test
    fun aQuotedReplyInLight() {
        show(fixtures.threadRow, fixtures.thread, showQuotes = true, theme = ThemeBase.Light)
        openPage("Katherine Johnson")
        compose.screenshot("read/quoted_light")
    }
}
