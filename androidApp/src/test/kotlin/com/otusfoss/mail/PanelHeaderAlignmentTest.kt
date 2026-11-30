package com.otusfoss.mail

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import com.otusfoss.core.designsystem.theme.OtusTheme
import com.otusfoss.mail.feature.inbox.presentation.screens.InboxScreen
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
class PanelHeaderAlignmentTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

    @Test
    fun iconAndTextStayAnchoredThroughModeChangesTypingAndClearing() {
        assertHeaderAnchors()
    }

    @Test
    @Config(qualifiers = "w320dp-h800dp-mdpi")
    fun enlargedTextKeepsTheSameAnchorsWithoutWrappingThePrompt() {
        compose.show {
            val density = LocalDensity.current.density
            CompositionLocalProvider(LocalDensity provides Density(density, fontScale = 2f)) {
                OtusTheme { InboxScreen(emptyList(), context = inboxContext()) }
            }
        }
        val layouts = textLayouts(prompt())
        assertEquals("The prompt stays on one line at larger text sizes", 1, layouts.single().lineCount)
        assertHeaderAnchors()
    }

    private fun assertHeaderAnchors() {
        val originalIcon = navigation("Open navigation")
        val originalBaseline = baseline(prompt())
        compose.mainClock.autoAdvance = false
        compose.onNodeWithContentDescription("Search mail").performClick()
        repeat(20) { frame ->
            compose.mainClock.advanceTimeByFrame()
            compose.waitForIdle()
            assertEquals("Icon moved in entering frame $frame", originalIcon, navigation("Back to inbox"))
            assertEquals(
                "Text baseline moved in entering frame $frame",
                originalBaseline,
                baseline(placeholder()),
                0.5f,
            )
        }
        compose.mainClock.autoAdvance = true
        val emptyField = field().fetchSemanticsNode().boundsInRoot
        field().performTextInput("hello")
        assertEquals("Typing must not resize the header", originalIcon, navigation("Back to inbox"))
        assertEquals(emptyField.top, field().fetchSemanticsNode().boundsInRoot.top, 0.5f)
        assertEquals(emptyField.height, field().fetchSemanticsNode().boundsInRoot.height, 0.5f)
        compose.onNodeWithContentDescription("Clear search").performClick()
        assertEquals(originalBaseline, baseline(placeholder()), 0.5f)
        compose.mainClock.autoAdvance = false
        compose.onNodeWithContentDescription("Back to inbox").performClick()
        repeat(20) { frame ->
            compose.mainClock.advanceTimeByFrame()
            compose.waitForIdle()
            assertEquals("Icon moved in returning frame $frame", originalIcon, navigation("Open navigation"))
            assertEquals("Text baseline moved in returning frame $frame", originalBaseline, baseline(prompt()), 0.5f)
        }
        compose.mainClock.autoAdvance = true
        val height =
            compose
                .onNodeWithContentDescription("Search mail")
                .fetchSemanticsNode()
                .boundsInRoot.height
        assertTrue(
            "The prompt keeps its accessible touch target",
            height >= 48 * compose.activity.resources.displayMetrics.density,
        )
    }

    private fun prompt(): SemanticsNodeInteraction = compose.onNodeWithText("Search mail", useUnmergedTree = true)

    private fun placeholder(): SemanticsNodeInteraction = compose.onNodeWithText("Search mail", useUnmergedTree = true)

    private fun field(): SemanticsNodeInteraction = compose.searchField()

    private fun navigation(description: String): Rect =
        compose.onNodeWithContentDescription(description).fetchSemanticsNode().boundsInRoot

    private fun baseline(node: SemanticsNodeInteraction): Float =
        node.fetchSemanticsNode().positionInRoot.y + textLayouts(node).single().firstBaseline

    private fun textLayouts(node: SemanticsNodeInteraction): List<TextLayoutResult> =
        buildList { node.performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(this) } }
}
