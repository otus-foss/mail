package com.otusfoss.mail

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.otusfoss.core.designsystem.theme.colors.OtusPalette
import com.otusfoss.mail.core.messages.domain.MailMessage
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** A long message scrolled down and back up a little. */
@RunWith(RobolectricTestRunner::class)
class ReadHeaderShrinkTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()
    private val fixtures = ReadViewFixtures

    private val pages = fixtures.thread.map { if (it.id == "g") it.copy(body = LONG_BODY) else it }

    private fun show(
        shown: List<MailMessage> = pages,
        ready: String = "6 messages",
    ) {
        val context = fixtures.read(shown)
        compose.showRead(shown.first(), fixtures.actions(), context, OtusPalette.Otus)
        compose.withStatusBar()
        compose.waitForShown(ready)
    }

    private fun scroll(by: Dp) {
        compose.onRoot().performTouchInput { swipe(center, center.copy(y = centerY - by.toPx()), SCROLL_MILLIS) }
        compose.waitForIdle()
    }

    private val sender get() = compose.onNodeWithContentDescription("From Grace Hopper. Show details")

    @Test
    fun readingShrinksTheHeaderAndScrollingUpBringsItBackWithTheHistory() {
        show()
        sender.assertIsDisplayed()
        scroll(SCREENFUL)
        compose.onNodeWithContentDescription("Back").assertIsDisplayed()
        compose.onNode(hasContentDescription("More actions") and isShown()).assertIsDisplayed()
        compose.shown("6 messages").assertDoesNotExist()
        compose.screenshot("read/scrolled")
        scroll(-NUDGE)
        sender.assertIsDisplayed()
        compose.screenshot("read/scrolled_back")
        compose.shown("6 messages").performClick()
        compose.onAllNodes(isSelectable()).onFirst().assertExists()
    }

    @Test
    fun aTapOpensALongSubjectUnderTheSmallHeaderToo() {
        show(pages.map { it.copy(subject = LONG_SUBJECT) })
        scroll(SCREENFUL)
        val subject = compose.onAllNodes(opensTheSubject and isShown()).onFirst()
        val folded = subject.getBoundsInRoot()
        subject.performClick()
        compose.waitForIdle()
        val opened = compose.onAllNodes(hasText(LONG_SUBJECT) and isShown()).onFirst().getBoundsInRoot()
        assertTrue("From $folded to $opened", opened.bottom - opened.top > folded.bottom - folded.top)
    }

    @Test
    fun scrollingUpBringsBackTheFilesOfAMailOnItsOwn() {
        show(pages.take(1), ready = FILES)
        scroll(SCREENFUL)
        scroll(-NUDGE)
        compose.shown(FILES).assertIsDisplayed()
    }

    private val opensTheSubject =
        SemanticsMatcher("opens the subject") {
            it.config.getOrNull(SemanticsActions.OnClick)?.label == "Show the whole subject"
        }

    private companion object {
        const val SCROLL_MILLIS = 600L
        val SCREENFUL = 300.dp
        val NUDGE = 60.dp
        const val FILES = "3 files"
        const val LONG_SUBJECT =
            "Q4 launch plan: the second wave for the European offices, its German terms, " +
                "the consent banner and the dates that move if legal needs another week"
        val LONG_BODY =
            List(24) {
                "Paragraph ${it + 1}. We go with two waves and never launch on a Friday."
            }.joinToString("\n\n")
    }
}
