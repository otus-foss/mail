package com.otusfoss.mail

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollToNode
import com.otusfoss.mail.app.MailPickers
import com.otusfoss.mail.core.files.PickedFile
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** The import sheet composes the rows on screen, not every card of a large file. */
@RunWith(RobolectricTestRunner::class)
class ImportPreviewTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()
    private val list = hasScrollToIndexAction() and hasAnyAncestor(isDialog())

    @Test
    fun onlyTheCardsOnScreenAreComposedWhileThePreviewOpensAndCloses() {
        import((1..CARDS).joinToString("\n") { card("Ruby Stein $it", "ruby$it@example.org") })
        assertEquals(0, composed(ADDRESS))
        val opening = composedPerFrame("Show preview")
        assertTrue("$opening", opening.max() in 1..MOST_ROWS)
        compose.onNodeWithText("ruby1$ADDRESS").assertIsDisplayed()
        val closing = composedPerFrame("Hide preview")
        assertTrue("$closing", closing.max() in 1..MOST_ROWS)
        assertEquals(0, composed(ADDRESS))
    }

    @Test
    fun thePreviewScrollsToTheLastCard() {
        import((1..CARDS).joinToString("\n") { card("Ruby Stein $it", "ruby$it@example.org") })
        compose.onNodeWithText("Show preview").clickWithoutTouch()
        compose.onNode(list).performScrollToNode(hasText("ruby$CARDS$ADDRESS"))
        compose.onNodeWithText("ruby$CARDS$ADDRESS").assertIsDisplayed()
    }

    @Test
    fun onlyTheUnreadableCardsOnScreenAreComposed() {
        import(card("Ruby Stein", "ruby@example.org") + "\n" + "$UNREADABLE\n".repeat(CARDS))
        assertTrue(composed("Card ") in 1..MOST_ROWS)
        compose.onNode(list).performScrollToNode(hasText("Show preview"))
        compose.onNodeWithText("Show preview").assertIsDisplayed()
    }

    /** Opens Contacts and picks [cards] as the file to import. */
    private fun import(cards: String) {
        val file = PickedFile("contacts.vcf", "text/vcard", cards.length.toLong()) { cards.encodeToByteArray() }
        val pickers = MailPickers(attachmentFiles = { listOf(file) }, savedFiles = ScreenFiles())
        compose.openContacts(FakeFolderServer().apply { contacts = FakeContactBooks() }, pickers = pickers)
        compose.chooseOption("Import from a file")
        compose.waitForText("Import contacts")
        compose.waitForIdle()
    }

    private fun composed(text: String): Int =
        compose.onAllNodes(hasText(text, substring = true) and hasAnyAncestor(isDialog())).fetchSemanticsNodes().size

    /** Taps [label] and counts the cards composed in each frame until the preview is still. */
    private fun composedPerFrame(label: String): List<Int> {
        compose.mainClock.autoAdvance = false
        compose.onNodeWithText(label).clickWithoutTouch()
        val counts =
            List(FRAMES) {
                compose.mainClock.advanceTimeByFrame()
                composed(ADDRESS)
            }
        compose.mainClock.autoAdvance = true
        compose.waitForIdle()
        return counts
    }

    private fun card(
        name: String,
        address: String,
    ) = "BEGIN:VCARD\nVERSION:4.0\nFN:$name\nEMAIL:$address\nEND:VCARD"

    private companion object {
        const val CARDS = 300
        const val ADDRESS = "@example.org"
        const val UNREADABLE = "BEGIN:VCARD\nVERSION:9.9\nEND:VCARD"

        /** The rows of the smallest touch target that fit in the test's 892 dp window, and some to spare. */
        const val MOST_ROWS = 25

        /** More than the 240 ms the preview takes to open. */
        const val FRAMES = 25
    }
}
