package com.otusfoss.mail

import androidx.compose.ui.test.junit4.ComposeTestRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick

/** Opens Settings from the sidebar, then taps each of [pages] in turn, such as "Mail behavior". */
internal fun ComposeTestRule.openSettings(vararg pages: String) {
    onNodeWithContentDescription("Open navigation").performClick()
    onNodeWithContentDescription("Settings").performClick()
    pages.forEach { onNodeWithText(it).performClick() }
}
