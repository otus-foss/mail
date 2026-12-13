package com.otusfoss.mail

import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import com.otusfoss.mail.core.settings.domain.FilterLayout
import com.otusfoss.mail.core.settings.domain.FilterSection
import com.otusfoss.mail.core.settings.domain.ListBehavior
import com.otusfoss.mail.core.settings.domain.MailBehavior
import com.otusfoss.mail.core.settings.presentation.MailBehaviorState
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Settings › Mail behavior › Filter panel, and the ordered sheets its rows open. */
@RunWith(RobolectricTestRunner::class)
class FilterPanelSettingsScreenshotTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()
    private val behavior = MailBehaviorState()

    @Test
    fun defaultPage() {
        compose.showSettingsPage(behavior, "Mail behavior", "Filter panel")
        compose.screenshot("settings/filter_panel")
    }

    @Test
    fun quickFiltersWaitWhileTheirSectionIsHidden() {
        val filters = FilterLayout(sections = listOf(FilterSection.Status, FilterSection.Sort))
        val hidden = MailBehaviorState(initial = MailBehavior(list = ListBehavior(filters = filters)))
        compose.showSettingsPage(hidden, "Mail behavior", "Filter panel")
        compose.screenshot("settings/filter_panel_no_quick")
    }

    @Test
    fun sectionsSheet() {
        compose.showSettingsPage(behavior, "Mail behavior", "Filter panel", "Sections")
        compose.screenshot("settings/filter_panel_sections_sheet")
    }

    @Test
    fun quickViewSheet() {
        compose.showSettingsPage(behavior, "Mail behavior", "Filter panel", "Quick view")
        compose.screenshot("settings/filter_panel_quick_view_sheet")
    }
}
