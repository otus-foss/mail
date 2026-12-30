package com.otusfoss.mail

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.SemanticsNodeInteraction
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
    fun aSwipeUpOnAWordOpensItsPart() {
        show()
        compose.waitForShown("3 files").dragUp(OPENING)
        compose.onNodeWithText("whiteboard.jpg").assertIsDisplayed()

        compose.onNodeWithText("6 messages").dragUp(OPENING)

        compose.waitForNode(isSelectable())
        compose.waitForNoNode(hasText("whiteboard.jpg"))
    }

    @Test
    fun aShortSwipeOpensNothing() {
        show()
        compose.waitForShown("3 files").dragUp(TOO_SHORT)
        compose.waitForIdle()
        compose.onNodeWithText("whiteboard.jpg").assertDoesNotExist()
    }

    @Test
    fun aDragOnTheCardScrollsThePageAndTheCardMakesWay() {
        showLong()
        // The card's own edge, left of the first word's cell, where nothing opens.
        compose.waitForShown("3 files").performTouchInput {
            val from = Offset(-CARD_EDGE.toPx(), centerY)
            swipe(from, from.copy(y = from.y - FAR.toPx()), DRAG_MILLIS)
        }
        compose.waitForIdle()
        compose.onNodeWithText("6 messages").assertIsNotDisplayed()
    }

    @Test
    fun whatWasOpenIsFoldedWhenTheCardComesBack() {
        showLong()
        compose.waitForShown("3 files").performClick()
        compose.onNodeWithText("whiteboard.jpg").assertIsDisplayed()
        compose.onNodeWithText("3 files").dragUp(FAR)
        compose.waitForIdle()
        compose.onNodeWithText("3 files").assertIsNotDisplayed()
        compose.waitForNoNode(hasText("whiteboard.jpg"))
    }

    private companion object {
        val FAR = 300.dp
        val OPENING = 100.dp
        val TOO_SHORT = 30.dp
        val CARD_EDGE = 4.dp
        val SWIPE = 200.dp
        val LONG_BODY = List(60) { "Paragraph ${it + 1}. We go with two waves." }.joinToString("\n\n")
    }
}

private const val DRAG_MILLIS = 1_000L

/** Drags the finger up by [by], slowly enough that the distance alone decides what opens. */
internal fun SemanticsNodeInteraction.dragUp(by: Dp) {
    performTouchInput { swipe(center, center.copy(y = centerY - by.toPx()), DRAG_MILLIS) }
}
