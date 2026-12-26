package com.otusfoss.mail

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.performClick
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The account switcher takes the list and the control panel out of TalkBack's reach, and leaves the action bar in it. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w390dp-h844dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.LEGACY)
class InboxCoverSemanticsTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()
    private val switcherButton = hasContentDescription("Showing mail from", substring = true)

    private fun reachable() = compose.onAllNodes(switcherButton).fetchSemanticsNodes().size

    @Test
    fun theAccountSwitcherHidesThePanelUnderIt() {
        compose.showControlInbox(actions = ReadViewFixtures.actions())
        assertEquals(1, reachable())
        compose.onNode(switcherButton).performClick()
        compose.waitForIdle()
        assertEquals("The panel under the switcher", 0, reachable())
        compose.onNode(hasContentDescription("New mail") and hasClickAction()).assertIsDisplayed()
    }
}
