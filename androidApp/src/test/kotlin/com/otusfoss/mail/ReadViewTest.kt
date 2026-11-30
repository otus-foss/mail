package com.otusfoss.mail

import androidx.activity.compose.setContent
import androidx.compose.foundation.clickable
import androidx.compose.material.ProvideTextStyle
import androidx.compose.material.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.swipeRight
import com.otusfoss.core.designsystem.theme.OtusTheme
import com.otusfoss.core.designsystem.theme.typography.panelTextStyle
import com.otusfoss.mail.core.messages.domain.MailMessage
import com.otusfoss.mail.core.messages.domain.OwnAddresses
import com.otusfoss.mail.feature.read.presentation.ReadDisplay
import com.otusfoss.mail.feature.read.presentation.components.NewFolderSheet
import com.otusfoss.mail.feature.read.presentation.screens.MessageScreen
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The Read view with demo mail: pages, strips, the ⋯ menu, images, and quotes. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w412dp-h892dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ReadViewTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()
    private val fixtures = ReadViewFixtures
    private val writer = RecordingWriter()
    private var unsubscribed = 0

    private fun show(
        row: MailMessage,
        pages: List<MailMessage> = listOf(row),
        cameFrom: Set<String> = emptySet(),
        newFolder: NewFolderSheet? = null,
        showQuotes: Boolean = false,
    ) {
        val own = OwnAddresses(mapOf("acc" to listOf(fixtures.alex.address)))
        val context =
            fixtures.read(pages, cameFrom, writer, { unsubscribed++ }, newFolder, own) {
                if (showQuotes) display = quotesShown(display)
            }
        compose.runOnUiThread {
            compose.activity.setContent {
                OtusTheme {
                    ProvideTextStyle(panelTextStyle()) {
                        MessageScreen(row, fixtures.actions(), null, context, cameFrom, onClose = {})
                    }
                }
            }
        }
        compose.waitForIdle()
    }

    /** [display] with replies showing their quotes, as the "Show quotes" setting does. */
    private fun quotesShown(display: ReadDisplay) = ReadDisplay({ true }, display.zen, display.setZen, display.today)

    private fun strip(description: String): SemanticsNodeInteraction {
        val strip = hasContentDescription(description, substring = true)
        compose.waitForNode(strip)
        return compose.onNode(strip)
    }

    private fun exists(text: String) =
        compose.onAllNodesWithText(text, substring = true).fetchSemanticsNodes().isNotEmpty()

    private fun openMenu() = compose.onNodeWithContentDescription("More actions").performClick()

    private fun showThread() = show(fixtures.threadRow, fixtures.thread, cameFrom = setOf("in"))

    @Test
    fun aThreadOpensOnItsNewestPageAndTheListJumpsToAnOlderOne() {
        showThread()
        strip("Grace Hopper, message 1 of 6").assertIsDisplayed()
        compose.screenshot("read/thread_newest")
        strip("Grace Hopper, message 1 of 6").performClick()
        compose.onNodeWithText("6 messages").assertIsDisplayed()
        assertTrue(exists("You"))
        compose.screenshot("read/thread_list")
        compose.onNode(hasText("Margaret Knuth", substring = true) and isSelectable()).performClick()
        strip("Margaret Knuth, message 5 of 6").assertIsDisplayed()
        compose.onNodeWithContentDescription("From Margaret Knuth. Show details").assertIsDisplayed()
    }

    @Test
    fun swipingLeftGoesBackInTime() {
        showThread()
        strip("Grace Hopper, message 1 of 6")
        compose.onNodeWithText("Let's lock it in", substring = true).performTouchInput { swipeLeft() }
        strip("Alex Doe, message 2 of 6").assertIsDisplayed()
    }

    @Test
    fun swipingTheThreadStripTurnsThePagesToo() {
        showThread()
        strip("Grace Hopper, message 1 of 6").performTouchInput { swipeLeft() }
        strip("Alex Doe, message 2 of 6").assertIsDisplayed()
        strip("Alex Doe, message 2 of 6").performTouchInput { swipeRight() }
        strip("Grace Hopper, message 1 of 6").assertIsDisplayed()
    }

    @Test
    fun theThreadStripNamesTheNextMessageOnceLettingGoWouldTurn() {
        showThread()
        val first = strip("Grace Hopper, message 1 of 6")
        val bounds = first.getBoundsInRoot()
        val start = first.fetchSemanticsNode().boundsInRoot.center
        val root = compose.onRoot()
        // The strip turns after a fifth of the width: a tenth is short of it, a tenth and a quarter past it.
        root.performTouchInput {
            down(start)
            repeat(DRAG_STEPS) { moveBy(Offset(-width / 10f / DRAG_STEPS, 0f)) }
        }
        first.assertIsDisplayed()
        root.performTouchInput { repeat(DRAG_STEPS) { moveBy(Offset(-width / 4f / DRAG_STEPS, 0f)) } }
        val next = strip("Alex Doe, message 2 of 6")
        assertEquals("The card stays put while a drag turns the page", bounds, next.getBoundsInRoot())
        root.performTouchInput { up() }
        next.assertIsDisplayed()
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
        strip("Grace Hopper, message 1 of 6").assertIsDisplayed()
    }

    @Test
    fun manyMessagesKeepTheDotsShortAndThePositionExact() {
        val pages = List(24) { i -> fixtures.thread[i % fixtures.thread.size].copy(id = "p$i", emailId = "p$i") }
        show(fixtures.threadRow, pages)
        strip("Grace Hopper, message 1 of 24").assertIsDisplayed()
        compose.screenshot("read/thread_many")
    }

    @Test
    fun aSingleMailWithNothingToAddHasNoStrip() {
        val alone = fixtures.invoice.copy(location = fixtures.invoice.location.copy(mailboxIds = setOf("cl")))
        show(alone, cameFrom = setOf("cl"))
        compose.onNodeWithText("Hi Alex", substring = true).assertIsDisplayed()
        assertTrue(!exists("Also in"))
        assertTrue(
            compose.onAllNodes(hasContentDescription("message 1 of", substring = true)).fetchSemanticsNodes().isEmpty(),
        )
    }

    @Test
    fun aSingleMailInAnotherFolderSaysWhereAndItsSheetAppliesTicks() {
        show(fixtures.invoice, cameFrom = setOf("cl"))
        compose.onNodeWithText("Also in").assertIsDisplayed()
        assertTrue(exists("Invoices"))
        compose.screenshot("read/also_in")
        compose.onNodeWithText("Also in").performClick()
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
        compose.onNodeWithText("Also in").performClick()
        compose.onNodeWithContentDescription("New folder").performClick()
        compose.onNodeWithText("Naming a folder in acc").performClick()
        assertTrue(exists("Folders"))
    }

    @Test
    fun theMenuActsOnThePageThenTheSenderThenTheConversation() {
        showThread()
        strip("Grace Hopper, message 1 of 6")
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
        assertTrue(!exists("Delete this message"))
        compose.screenshot("read/menu")
    }

    @Test
    fun aNewsletterOffersUnsubscribeAndConfirmsInPlace() {
        show(fixtures.digest)
        compose.waitUntil(TIMEOUT) { exists("Images blocked for privacy") && exists("Mailing list") }
        compose.screenshot("read/newsletter")
        compose.onNode(hasText("Unsubscribe") and hasClickAction()).performClick()
        // The card goes and only the Archive button stays where Unsubscribe was.
        compose.onNode(hasText("Archive 23") and hasClickAction()).assertIsDisplayed()
        assertTrue(!exists("Mailing list"))
        compose.screenshot("read/newsletter_unsubscribed")
        compose.onNode(hasText("Show") and hasClickAction()).performClick()
        compose.onNodeWithText("Images shown").assertIsDisplayed()
        compose.screenshot("read/images_shown")
        compose.onNode(hasText("Hide") and hasClickAction()).performClick()
        compose.onNodeWithText("Images blocked for privacy").assertIsDisplayed()
    }

    @Test
    fun theFilesPillOpensTheFilesInThePanel() {
        showThread()
        compose.waitUntil(TIMEOUT) {
            compose.onAllNodesWithContentDescription("Show 3 files").fetchSemanticsNodes().isNotEmpty()
        }
        assertTrue(!exists("3 attachments"))
        compose.onNodeWithContentDescription("Show 3 files").performClick()
        // A file card names its file only in its description.
        compose.waitUntil(TIMEOUT) {
            compose
                .onAllNodesWithContentDescription("whiteboard.jpg", substring = true)
                .fetchSemanticsNodes()
                .isNotEmpty()
        }
        compose.screenshot("read/attachments")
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
        strip("Grace Hopper, message 1 of 6").performClick()
        compose.onNode(hasText("Katherine Johnson", substring = true) and isSelectable()).performClick()
        strip("Katherine Johnson, message").assertIsDisplayed()
        compose.onNodeWithText("Show quoted text").assertDoesNotExist()
    }

    @Test
    fun aQuotedReplyFoldsItsQuoteWhenQuotesAreShown() {
        show(fixtures.threadRow, fixtures.thread, cameFrom = setOf("in"), showQuotes = true)
        strip("Grace Hopper, message 1 of 6").performClick()
        compose.onNode(hasText("Katherine Johnson", substring = true) and isSelectable()).performClick()
        compose.onNodeWithText("Show quoted text").assertIsDisplayed()
        compose.screenshot("read/quoted")
        compose.onNodeWithText("Show quoted text").performClick()
        compose.onNodeWithText("Hide quoted text").assertIsDisplayed()
    }

    private companion object {
        const val TIMEOUT = 5_000L
        const val DRAG_STEPS = 8
    }
}
