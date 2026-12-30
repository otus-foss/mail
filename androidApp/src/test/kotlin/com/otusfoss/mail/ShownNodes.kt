package com.otusfoss.mail

import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.ComposeTestRule
import androidx.compose.ui.test.onLast

/** Matches what is on screen, unlike the same line on a mail one swipe away. */
internal fun isShown() = SemanticsMatcher("is on screen") { it.layoutInfo.isPlaced && !it.boundsInRoot.isEmpty }

/** The node on screen that reads [text]. A line grown over the page lies on top of the page's own, so the last wins. */
internal fun ComposeTestRule.shown(text: String) = onAllNodes(hasText(text) and isShown()).onLast()

/** Waits for [text] to come on screen, then returns it as [shown] does. */
internal fun ComposeTestRule.waitForShown(text: String): SemanticsNodeInteraction {
    waitForNode(hasText(text) and isShown())
    return shown(text)
}
