package com.otusfoss.mail

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.doubleClick
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.junit4.ComposeTestRule
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import com.otusfoss.core.designsystem.theme.OtusTheme
import com.otusfoss.mail.core.messages.domain.MailAttachment
import com.otusfoss.mail.feature.read.presentation.screens.MessageScreen
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.GraphicsMode

private const val SECOND = "Q3-plan.pdf"
private const val WORD = "4 files"

/** The viewer keeps the place and zoom of the file it shows, and hands them to no other file. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class FileViewerPlaceTest {
    @get:Rule val compose = createEmptyComposeRule()
    private val files = ScreenFiles()
    private val context =
        viewerContext(
            files,
            attachments = ReadViewFixtures.attachments + MailAttachment(SECOND, "application/pdf", 98_304, "b4"),
        )

    private fun launch() =
        launchContent {
            OtusTheme {
                MessageScreen(ReadViewFixtures.threadRow, ReadViewFixtures.actions(), context, onClose = {})
            }
        }

    @Test
    fun aRecreatedScreenShowsTheSamePlaceAtTheSameZoom() {
        launch().use { scenario ->
            val fresh = compose.openAtTop(PLAN)
            val before = compose.zoomAndScroll(from = fresh)

            scenario.recreate()

            compose.waitFor { files.pages.opened.size == 2 }
            compose.waitForNode(hasContentDescription("of 3", substring = true))
            assertSamePlace(before, compose.viewerPlace())
        }
    }

    @Test
    fun theNextFileStartsAtTheTopUnzoomed() {
        launch().use {
            val fresh = compose.openAtTop(PLAN)
            compose.zoomAndScroll(from = fresh)
            compose.closeViewer()

            compose.openListedFile(SECOND)
            compose.waitForNode(hasContentDescription("Page 1 of 3"))
            assertSamePlace(fresh, compose.viewerPlace())
        }
    }

    @Test
    fun theNextFileStartsAtTheTopWhenTheLastOneWasGoneAfterRecreation() {
        launch().use { scenario ->
            val fresh = compose.openAtTop(PLAN)
            compose.zoomAndScroll(from = fresh)
            files.pages.readable = false
            scenario.recreate()
            compose.waitForShown("Can't show this file")
            compose.closeViewer()
            files.pages.readable = true

            assertSamePlace(fresh, compose.openAtTop(SECOND))
        }
    }

    private fun ComposeTestRule.openAtTop(name: String): ViewerPlace {
        openFile(name, WORD)
        waitForNode(hasContentDescription("Page 1 of 3"))
        return viewerPlace()
    }
}

/**
 * Where the viewer is: each composed page with its position, then how far it has scrolled down and
 * sideways, and how far it can, which grows with the zoom.
 */
private class ViewerPlace(
    val pages: List<String>,
    val positions: List<Offset>,
    val down: Float,
    val downMost: Float,
    val across: Float,
    val acrossMost: Float,
) {
    override fun toString() = "$pages at $positions, scrolled $down of $downMost down and $across of $acrossMost across"
}

private fun ComposeTestRule.viewerPlace(): ViewerPlace {
    waitForIdle()
    val pages = onAllNodes(hasContentDescription("Page ", substring = true)).fetchSemanticsNodes()
    val scroller =
        onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.HorizontalScrollAxisRange))
            .fetchSemanticsNodes()
            .single { it.config.getOrNull(SemanticsProperties.VerticalScrollAxisRange) != null }
    val down = scroller.config[SemanticsProperties.VerticalScrollAxisRange]
    val across = scroller.config[SemanticsProperties.HorizontalScrollAxisRange]
    return ViewerPlace(
        pages.map { it.config[SemanticsProperties.ContentDescription].single() },
        pages.map { it.positionInRoot },
        down.value(),
        down.maxValue(),
        across.value(),
        across.maxValue(),
    )
}

/** Zooms in with a double tap and drags on down and to the side, away from where [from] is. */
private fun ComposeTestRule.zoomAndScroll(from: ViewerPlace): ViewerPlace {
    onRoot().performTouchInput { doubleClick(center) }
    waitForIdle()
    repeat(2) {
        onRoot().performTouchInput {
            swipe(center + Offset(60f, 500f), center - Offset(60f, 500f), durationMillis = 600)
        }
        waitForIdle()
    }
    val place = viewerPlace()
    assertTrue("not zoomed: $place", place.acrossMost > from.acrossMost)
    // Off the middle and off the edge, so only a restored place puts it back here.
    assertTrue("not moved sideways: $place", place.across > place.acrossMost / 2 && place.across < place.acrossMost)
    assertTrue("not scrolled down: $place", place.down > from.down && place.down < place.downMost)
    return place
}

private fun assertSamePlace(
    expected: ViewerPlace,
    actual: ViewerPlace,
) {
    val message = "expected $expected\nbut was $actual"
    assertEquals(message, expected.pages, actual.pages)

    fun ViewerPlace.numbers() =
        (positions.flatMap { listOf(it.x, it.y) } + listOf(down, downMost, across, acrossMost)).toFloatArray()
    assertArrayEquals(message, expected.numbers(), actual.numbers(), ONE_PIXEL)
}

private const val ONE_PIXEL = 1f
