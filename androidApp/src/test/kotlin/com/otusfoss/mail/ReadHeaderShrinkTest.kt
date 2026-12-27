package com.otusfoss.mail

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotDisplayed
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.otusfoss.core.designsystem.theme.colors.OtusPalette
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** A long message scrolled down, back up a little, and to its end. */
@RunWith(RobolectricTestRunner::class)
class ReadHeaderShrinkTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()
    private val fixtures = ReadViewFixtures

    private val pages = fixtures.thread.map { if (it.id == "g") it.copy(body = LONG_BODY) else it }

    private fun show(palette: OtusPalette = OtusPalette.Otus) {
        val context = fixtures.read(pages)
        compose.showRead(pages.first(), fixtures.actions(), context, palette)
        compose.withStatusBar()
        compose.waitForShown("6 messages")
    }

    private fun scroll(by: Dp) {
        compose.onRoot().performTouchInput { swipe(center, center.copy(y = centerY - by.toPx()), SCROLL_MILLIS) }
        compose.waitForIdle()
    }

    private val sender get() = compose.onNodeWithContentDescription("From Grace Hopper. Show details")

    @Test
    fun readingFoldsTheHeaderAndTheCardAndScrollingUpBringsThemBack() {
        show()
        sender.assertIsDisplayed()
        scroll(SCREENFUL)
        compose.onNodeWithContentDescription("Back").assertIsDisplayed()
        compose.onNode(hasContentDescription("More actions") and isShown()).assertIsDisplayed()
        compose.onNodeWithText("6 messages").assertIsNotDisplayed()
        compose.screenshot("read/scrolled")
        scroll(-NUDGE)
        sender.assertIsDisplayed()
        compose.screenshot("read/scrolled_back")
        compose.shown("6 messages").performClick()
        compose.onAllNodes(isSelectable()).onFirst().assertExists()
    }

    @Test
    fun theCardWaitsAtTheEndOfTheMail() {
        show()
        repeat(SCREENFULS) { scroll(SCREENFUL) }
        compose.onNodeWithText("6 messages").assertIsDisplayed()
        compose.screenshot("read/scrolled_end")
        val card = compose.onNodeWithText("6 messages").getBoundsInRoot()
        val text = compose.onNodeWithText("Paragraph 24", substring = true).getBoundsInRoot()
        assertTrue("the card covers the last line", text.bottom <= card.top)
    }

    private companion object {
        const val SCROLL_MILLIS = 600L
        val SCREENFUL = 300.dp
        val NUDGE = 60.dp
        const val SCREENFULS = 12
        val LONG_BODY =
            List(24) {
                "Paragraph ${it + 1}. We go with two waves and never launch on a Friday."
            }.joinToString("\n\n")
    }
}
