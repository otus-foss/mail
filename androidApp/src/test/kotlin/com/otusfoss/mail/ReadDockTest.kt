package com.otusfoss.mail

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotDisplayed
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpRect
import androidx.compose.ui.unit.dp
import com.otusfoss.mail.core.messages.domain.MailMessage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.GraphicsMode

/** The card above the bar: where it stands, what it opens, and how it makes way for reading. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ReadDockTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()
    private val fixtures = ReadViewFixtures

    private fun show(
        message: MailMessage = fixtures.threadRow,
        pages: List<MailMessage> = fixtures.thread,
    ) {
        compose.showRead(message, fixtures.actions(), fixtures.read(pages))
        compose.withStatusBar()
    }

    /** A conversation whose open mail is longer than the screen. */
    private fun showLong() =
        show(
            fixtures.threadRow.copy(body = LONG_BODY),
            fixtures.thread.map { if (it.id == fixtures.threadRow.id) it.copy(body = LONG_BODY) else it },
        )

    private fun bounds(text: String): DpRect = compose.onNodeWithText(text).getBoundsInRoot()

    private val body get() = compose.onNode(hasText("Let's lock it in", substring = true)).getBoundsInRoot()

    private fun drag(
        text: String,
        by: Dp,
    ) {
        compose
            .onNodeWithText(
                text,
            ).performTouchInput { swipe(center, center.copy(y = centerY - by.toPx()), DRAG_MILLIS) }
        compose.waitForIdle()
    }

    @Test
    fun openingTheFilesMovesNeitherTheWordNorTheText() {
        show()
        compose.waitForShown("3 files")
        val word = bounds("3 files")
        val text = body

        compose.onNodeWithText("3 files").performClick()

        val file = bounds("whiteboard.jpg")
        assertTrue("the files are not above their word", file.bottom <= word.top)
        assertEquals(word, bounds("3 files"))
        assertEquals(text, body)
    }

    @Test
    fun oneThingIsOpenAtATime() {
        show()
        compose.waitForShown("3 files").performClick()
        compose.onNodeWithText("whiteboard.jpg").assertIsDisplayed()
        compose.onNodeWithText("6 messages").performClick()
        compose.waitForNode(isSelectable())
        compose.waitForNoNode(hasText("whiteboard.jpg"))
    }

    @Test
    fun aSwipeOnTheCardTurnsThePage() {
        show()
        compose.waitForShown("3 files").performTouchInput { swipeLeft(startX = right, endX = left - SWIPE.toPx()) }
        compose.waitForShown("5 of 6").assertIsDisplayed()
    }

    @Test
    fun aDragOnTheCardScrollsThePageAndTheCardMakesWay() {
        showLong()
        compose.waitForShown("6 messages")
        drag("6 messages", by = FAR)
        compose.onNodeWithText("6 messages").assertIsNotDisplayed()
    }

    @Test
    fun whatWasOpenIsFoldedWhenTheCardComesBack() {
        showLong()
        compose.waitForShown("3 files").performClick()
        compose.onNodeWithText("whiteboard.jpg").assertIsDisplayed()
        drag("3 files", by = FAR)
        compose.onNodeWithText("3 files").assertIsNotDisplayed()
        compose.waitForNoNode(hasText("whiteboard.jpg"))
    }

    private companion object {
        const val DRAG_MILLIS = 1_000L
        val FAR = 300.dp
        val SWIPE = 200.dp
        val LONG_BODY = List(60) { "Paragraph ${it + 1}. We go with two waves." }.joinToString("\n\n")
    }
}
