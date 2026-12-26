package com.otusfoss.mail

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.junit4.ComposeTestRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.text.TextLayoutResult
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue

/**
 * Checks that no letter of [text] is cut or faded. The semantics lay the text out again at the most
 * width it could have, and then report a narrower text as overflowing, so this measures its lines.
 */
internal fun ComposeTestRule.assertWhole(text: String) = onNodeWithText(text, useUnmergedTree = true).assertWhole()

/** The same check for one text among several that say the same. */
internal fun SemanticsNodeInteraction.assertWhole() {
    val layouts = mutableListOf<TextLayoutResult>()
    performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
    with(layouts.single()) {
        val text = layoutInput.text
        assertFalse("$text has more lines", multiParagraph.didExceedMaxLines)
        repeat(lineCount) { line ->
            val width = getLineRight(line) - getLineLeft(line)
            assertTrue("$text is $width wide in ${size.width}", width <= size.width)
        }
    }
}
