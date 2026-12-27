package com.otusfoss.mail

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.SoftwareKeyboardController
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.otusfoss.core.designsystem.theme.OtusTheme
import com.otusfoss.mail.core.settings.domain.InboxPill
import com.otusfoss.mail.core.settings.presentation.InboxPills
import com.otusfoss.mail.feature.inbox.presentation.InboxContext
import com.otusfoss.mail.feature.inbox.presentation.screens.InboxScreen
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import kotlin.math.abs

@RunWith(RobolectricTestRunner::class)
class InboxHeaderActionsTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

    @Test
    fun tappingPromptFocusesSearchRequestsKeyboardAndRevealsSearchSettings() {
        var keyboardRequested = false
        val keyboard =
            object : SoftwareKeyboardController {
                override fun show() {
                    keyboardRequested = true
                }

                override fun hide() = Unit
            }
        compose.show {
            CompositionLocalProvider(LocalSoftwareKeyboardController provides keyboard) {
                OtusTheme { InboxScreen(emptyList(), context = inboxContext()) }
            }
        }
        compose.openSearch()
        compose.searchField().assertIsFocused()
        compose.onNodeWithText("Subject").assertIsDisplayed()
        compose.onNodeWithText("Has files").assertIsDisplayed()
        compose.onNodeWithContentDescription("All filters").assertIsDisplayed()
        compose.runOnIdle { assertTrue("Opening search requests the software keyboard", keyboardRequested) }
    }

    @Test
    fun defaultFilterButtonOpensFiltersWithoutStartingSearch() {
        compose.onNodeWithContentDescription("Open filters").assertIsDisplayed().performClick()
        compose.filterTab("Unread").performClick()
        compose.onNodeWithContentDescription("Show ", substring = true).performClick()
        compose.onNodeWithText("Search mail").assertIsDisplayed()
        compose.searchField().assertDoesNotExist()
        compose.onNodeWithText("Unread").assertIsOn()
        compose.onNodeWithContentDescription("Open filters, 1 active").assertIsDisplayed()
    }

    @Test
    fun accessibilityServicesOpenTheQuickViewWithoutStartingASearch() {
        compose.waitForIdle()
        val open =
            compose
                .onNodeWithContentDescription("Open filters")
                .fetchSemanticsNode()
                .config[SemanticsActions.CustomActions]
                .single { it.label == "Open quick view" }
        compose.runOnUiThread { open.action() }
        compose.waitForIdle()
        compose.onNodeWithContentDescription("All filters").assertIsDisplayed()
        compose.searchField().assertDoesNotExist()
    }

    @Test
    fun withoutPillsTheFilterButtonMovesIntoTheHeaderAndTheListMovesUp() {
        fun show(pills: List<InboxPill>) =
            compose.show {
                OtusTheme { InboxScreen(emptyList(), context = inboxContext { this.pills = InboxPills(pills) }) }
            }

        fun bounds(node: SemanticsNodeInteraction) = node.fetchSemanticsNode().boundsInRoot
        show(InboxPill.defaults(readLater = false))
        val prompt = bounds(compose.onNodeWithText("Search mail"))
        assertTrue("With pills, the button ends their row", bounds(filters()).top >= prompt.bottom)
        val listWithPills = bounds(compose.onNodeWithText("Your inbox is empty")).top
        show(emptyList())
        val button = bounds(filters())
        assertTrue("Without pills, it sits beside the prompt", abs(button.center.y - prompt.center.y) < 2f)
        assertTrue(bounds(compose.onNodeWithText("Your inbox is empty")).top < listWithPills)
        // Search still lists its filters, and the button stays available.
        compose.openSearchResults()
        compose.onNodeWithText("People").assertIsDisplayed()
        filters().assertIsDisplayed()
    }

    private fun filters() = compose.onNodeWithContentDescription("Open filters", substring = true)

    @Test
    fun navigationChevronIsAvailableAndSearchBackReturnsToPrompt() {
        compose.onNodeWithContentDescription("Open navigation").assertIsDisplayed().assertIsEnabled()
        compose.openSearchResults()
        compose.onNodeWithContentDescription("Back to inbox").performClick()
        compose.onNodeWithText("Search mail").assertIsDisplayed()
        compose.onNodeWithContentDescription("Open navigation").assertIsEnabled()
    }
}
