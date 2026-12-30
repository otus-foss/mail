package com.otusfoss.mail

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.click
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.test.swipeDown
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.swipeRight
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.unit.dp
import com.otusfoss.core.designsystem.shared.feedback.components.ToastState
import com.otusfoss.core.designsystem.shared.sidebar.components.SidebarState
import com.otusfoss.core.designsystem.shared.sidebar.components.SidebarSwipeArea
import com.otusfoss.core.designsystem.theme.OtusTheme
import com.otusfoss.mail.feature.read.presentation.screens.MessageScreen
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.GraphicsMode

/** A mail's PDFs and images open inside the app, over the mail, and Back returns to it. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class FileViewerTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()
    private val files = ScreenFiles()
    private val toasts = ToastState()
    private var closed = 0

    private fun show(body: String? = null) =
        compose.showRead(
            ReadViewFixtures.threadRow,
            ReadViewFixtures.actions(),
            viewerContext(files, toasts, body = body),
            onClose = { closed++ },
        )

    private fun gone(text: String) = compose.onAllNodes(hasText(text)).assertCountEquals(0)

    private fun closedViewer() = compose.onAllNodes(hasContentDescription(OPEN_IN_APP)).assertCountEquals(0)

    private fun said(text: String) = compose.waitFor { toasts.messages.any { it.text == text } }

    @Test
    fun aPdfOpensInTheViewerWithItsPagesAndHidesTheMail() {
        show()
        compose.openFile(PLAN)

        compose.waitForNode(hasContentDescription("Page 1 of 3"))
        compose.onNodeWithText(PLAN).assertIsDisplayed()
        assertEquals(listOf("g" to PLAN), files.viewed)
        assertEquals(emptyList<Pair<String, String>>(), files.opened)
        // Screen readers find only the viewer.
        gone("3 files")
    }

    @Test
    fun anImageOpensAsOnePageNamedByItsFile() {
        show()
        compose.openFile(PICTURE)

        compose.waitForNode(hasContentDescription(PICTURE))
        assertEquals(listOf("g" to PICTURE), files.viewed)
    }

    @Test
    fun anotherKindOfFileStillOpensInAnotherApp() {
        show()
        compose.waitForShown("3 files").performClick()
        compose.shown("numbers.xlsx").performClick()

        compose.waitFor { files.opened == listOf("g" to "numbers.xlsx") }
        closedViewer()
    }

    @Test
    fun theViewersChevronReturnsToTheMailAndReleasesTheFile() {
        show()
        compose.openFile(PLAN)
        compose.waitFor { files.pages.open == listOf(PLAN) }

        compose.closeViewer()

        compose.waitFor { files.pages.open.isEmpty() }
        closedViewer()
        compose.shown("3 files").assertIsDisplayed()
        assertEquals(0, closed)
    }

    @Test
    fun backClosesTheViewerBeforeTheMail() {
        show()
        compose.openFile(PLAN)

        compose.back()
        closedViewer()
        assertEquals(0, closed)
        compose.passDoubleTap()

        compose.back()
        assertEquals(1, closed)
    }

    @Test
    fun aDoubleTapOnTheViewersBackLeavesTheMailOpen() {
        show()
        compose.openFile(PLAN)
        val chevron =
            compose
                .onNodeWithContentDescription("Back")
                .fetchSemanticsNode()
                .boundsInRoot.center

        compose.mainClock.autoAdvance = false
        compose.onRoot().performTouchInput { click(chevron) }
        compose.mainClock.advanceTimeByFrame()
        compose.mainClock.advanceTimeByFrame()
        compose.onRoot().performTouchInput { click(chevron) }
        compose.mainClock.autoAdvance = true
        compose.waitForIdle()

        closedViewer()
        assertEquals(0, closed)
    }

    @Test
    fun theViewerClosesBackOntoTheSameScrollPlace() {
        show(body = (1..LONG).joinToString("\n\n") { "Paragraph $it of the launch plan." })
        val text = { compose.onNodeWithText("Paragraph 20 of", substring = true).fetchSemanticsNode().positionInRoot }
        compose.waitForShown("3 files")
        val top = text()
        compose.onRoot().performTouchInput { swipeUp() }
        // Scrolling down folds the card away; a short way back up brings it again.
        compose.onRoot().performTouchInput { swipeDown(startY = centerY, endY = centerY + 80.dp.toPx()) }
        compose.waitForShown("3 files")
        val before = text()
        assertTrue("the mail did not scroll", before.y < top.y)

        compose.openFile(PLAN)
        compose.closeViewer()

        compose.waitForShown("3 files")
        assertEquals(before, text())
    }

    @Test
    fun theBarOpensTheFileInAnotherAppAndSavesIt() {
        show()
        compose.openFile(PLAN)

        compose.onNodeWithContentDescription(OPEN_IN_APP).performClick()
        compose.waitFor { files.opened == listOf("g" to PLAN) }
        compose.onNodeWithContentDescription("Download").performClick()

        said("Saved to Downloads")
        assertEquals(listOf(PLAN), files.saved)
        compose.onNodeWithContentDescription(OPEN_IN_APP).assertIsDisplayed()
    }

    @Test
    fun aFileNoAppCanOpenSaysSo() {
        files.opens = false
        show()
        compose.openFile(PLAN)

        compose.onNodeWithContentDescription(OPEN_IN_APP).performClick()

        said("Couldn't open $PLAN")
    }

    @Test
    fun theToastStandsRightAboveTheViewersBar() {
        compose.showDated(ReadViewFixtures.threadRow, viewerContext(files, toasts))
        compose.openFileUnderItsToast(PLAN)

        val toast = compose.onNodeWithText("Opened $PLAN").getBoundsInRoot()
        val button = compose.onNodeWithContentDescription(OPEN_IN_APP).getBoundsInRoot()

        assertTrue("the toast ends ${button.top - toast.bottom} above the bar", button.top - toast.bottom < TOAST_ROOM)
    }

    @Test
    fun aFileThatCannotBeShownSaysSoAndKeepsBothButtons() {
        files.pages.readable = false
        show()
        compose.openFile(PLAN)

        compose.waitForShown("Can't show this file").assertIsDisplayed()
        compose.onNodeWithContentDescription(OPEN_IN_APP).performClick()
        compose.onNodeWithContentDescription("Download").performClick()

        compose.waitFor { files.opened.size == 1 && files.saved == listOf(PLAN) }
    }

    @Test
    fun sidewaysDragsOnTheViewerNeitherOpenTheSidebarNorTurnTheMail() {
        val sidebar = SidebarState()
        val context = viewerContext(files, toasts)
        compose.show {
            OtusTheme {
                SidebarSwipeArea(sidebar) {
                    MessageScreen(ReadViewFixtures.threadRow, ReadViewFixtures.actions(), context, onClose = {})
                }
            }
        }
        compose.openFile(PLAN)
        val panel =
            compose
                .onNodeWithText(PLAN)
                .fetchSemanticsNode()
                .boundsInRoot.center.y

        compose.onRoot().performTouchInput { swipeRight(startX = 100f, endX = right - 50f, durationMillis = 200) }
        compose.onRoot().performTouchInput {
            swipe(Offset(100f, panel), Offset(right - 50f, panel), durationMillis = 200)
        }
        compose.onRoot().performTouchInput { swipeLeft() }
        compose.waitForIdle()
        assertFalse("the sidebar opened over the viewer", sidebar.isOpen)

        compose.closeViewer()
        compose.waitForShown("6 messages").assertIsDisplayed()
    }

    private companion object {
        const val LONG = 60
        val TOAST_ROOM = 40.dp
    }
}
