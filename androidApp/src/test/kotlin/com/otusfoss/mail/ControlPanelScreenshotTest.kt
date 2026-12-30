package com.otusfoss.mail

import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import com.otusfoss.core.designsystem.theme.colors.ThemeBase
import com.otusfoss.core.designsystem.theme.tokens.layout.PanelTokens
import com.otusfoss.mail.core.settings.domain.QuickViewModule
import com.otusfoss.mail.feature.inbox.presentation.QuickViewContext
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** Each state of the control panel design, in the Otus theme, and the inbox and Read view in the other themes too. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w390dp-h844dp-xxhdpi")
class ControlPanelScreenshotTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

    @Test
    fun inboxInEveryTheme() =
        ThemeBase.entries.forEach { base ->
            compose.showControlInbox(palette(base))
            compose.screenshot("control_panel/inbox_top_${base.name.lowercase()}")
        }

    @Test
    fun inboxHalfCollapsed() {
        compose.showControlInbox()
        compose.holdScrolledBy(PanelTokens.collapseDistance / 2)
        compose.screenshot("control_panel/inbox_collapse_50")
    }

    @Test
    fun inboxScrolled() {
        compose.showControlInbox()
        compose.onRoot().performTouchInput { swipeUp(startY = centerY + 300, endY = centerY - 300) }
        compose.screenshot("control_panel/inbox_scrolled")
    }

    @Test
    fun search() {
        compose.showControlInbox()
        compose.onNodeWithContentDescription("Search mail").performClick()
        compose.searchField().performTextInput("launch")
        compose.screenshot("control_panel/search")
    }

    @Test
    fun filters() {
        compose.showControlInbox()
        compose.onNodeWithContentDescription("Open filters", substring = true).performClick()
        compose.screenshot("control_panel/filters")
    }

    @Test
    fun quickView() {
        compose.showControlInbox()
        compose.pullDownQuickView()
        compose.screenshot("control_panel/quick_view")
    }

    @Test
    fun quickViewOfAddressesAndFilesInLight() {
        compose.showControlInbox(palette(ThemeBase.Light), quick = addressesAndFiles)
        compose.pullDownQuickView()
        compose.screenshot("control_panel/quick_view_addresses_files_light")
    }

    @Test
    fun quickViewInLargeText() {
        RuntimeEnvironment.setFontScale(LARGE_TEXT)
        compose.showControlInbox()
        compose.pullDownQuickView()
        compose.screenshot("control_panel/quick_view_large_text")
    }

    @Test
    fun selecting() = selectThree("control_panel/selecting", ThemeBase.Otus)

    @Test
    fun selectingInLight() = selectThree("control_panel/selecting_light", ThemeBase.Light)

    @Test
    fun accountSwitcherLeavesTheActionBarBright() {
        compose.showControlInbox(actions = ReadViewFixtures.actions())
        compose.onNode(hasContentDescription("Showing mail from", substring = true)).performClick()
        compose.screenshot("control_panel/accounts")
    }

    @Test
    fun accountSwitcherInLight() {
        compose.showControlInbox(palette(ThemeBase.Light), actions = ReadViewFixtures.actions())
        compose.onNode(hasContentDescription("Showing mail from", substring = true)).performClick()
        compose.screenshot("control_panel/accounts_light")
    }

    @Test
    fun readInEveryTheme() =
        ThemeBase.entries.forEach { base ->
            compose.showControlRead(palette(base))
            compose.screenshot("control_panel/read_${base.name.lowercase()}")
        }

    @Test
    fun settingsSearch() {
        compose.withStatusBar()
        compose.openSettings()
        compose.screenshot("control_panel/settings")
        compose.mainClock.autoAdvance = false
        compose.onNodeWithContentDescription("Search settings").performClick()
        compose.mainClock.advanceTimeBy(SEARCH_HALF_MILLIS)
        compose.screenshot("control_panel/settings_search_50")
        compose.mainClock.autoAdvance = true
        compose.screenshot("control_panel/settings_search_100")
    }

    private fun selectThree(
        name: String,
        base: ThemeBase,
    ) {
        compose.showControlInbox(palette(base), actions = ReadViewFixtures.actions(systemFolders))
        compose.startSelecting("Q4 launch plan")
        compose.onNodeWithText("Notes from Thursday").performClick()
        compose.onNodeWithText("Launch numbers").performClick()
        compose.screenshot(name)
    }

    private companion object {
        /** Half of the search field's 300 ms growth at the Regular speed. */
        const val SEARCH_HALF_MILLIS = 150L

        const val LARGE_TEXT = 1.5f

        val addressesAndFiles =
            QuickViewContext(
                listOf(QuickViewModule.Addresses, QuickViewModule.RecentFiles),
                ControlPanelFixtures.quickTargets,
            )
    }
}
