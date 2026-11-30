package com.otusfoss.mail

import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import com.otusfoss.mail.app.App
import com.otusfoss.mail.core.settings.domain.MailBehavior
import com.otusfoss.mail.core.settings.domain.MailboxStyle
import com.otusfoss.mail.core.settings.domain.SidebarBehavior
import com.otusfoss.mail.core.settings.domain.SidebarCount
import com.otusfoss.mail.core.settings.domain.SidebarLayout
import com.otusfoss.mail.core.settings.domain.SidebarSection
import com.otusfoss.mail.core.settings.presentation.MailBehaviorState
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** The sidebar, and Settings › Mail behavior › Sidebar with its Pinned page in both styles and their choice sheets. */
@RunWith(RobolectricTestRunner::class)
class SidebarSettingsScreenshotTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

    private fun behavior(layout: SidebarLayout = SidebarLayout()) =
        MailBehaviorState(initial = MailBehavior(sidebar = SidebarBehavior(layout)))

    @Test
    fun defaultPage() {
        compose.showSettingsPage(behavior(), "Mail behavior", "Sidebar")
        compose.screenshot("settings/sidebar")
    }

    @Test
    fun pinnedHiddenWithTotalsAndNoFolderColors() {
        val layout =
            SidebarLayout(hidden = setOf(SidebarSection.Mailboxes), counts = SidebarCount.Total, folderColors = false)
        compose.showSettingsPage(behavior(layout), "Mail behavior", "Sidebar")
        compose.screenshot("settings/sidebar_pinned_hidden")
    }

    @Test
    fun drawerWithPinnedTiles() {
        showDrawer(behavior())
        compose.screenshot("settings/sidebar_drawer_grid")
    }

    @Test
    fun drawerWithPinnedRowsAndTotals() {
        showDrawer(behavior(SidebarLayout(mailboxes = MailboxStyle.Rows, counts = SidebarCount.Total)))
        compose.screenshot("settings/sidebar_drawer_rows")
    }

    /** Opens the sidebar the page arranges, once Ada's folders have loaded. */
    private fun showDrawer(state: MailBehaviorState) {
        compose.show { App(services = FakeFolderServer().services(), behaviorState = state) }
        compose.onNodeWithContentDescription("Open navigation").performClick()
        compose.waitForText("Receipts")
        compose.waitForIdle()
    }

    @Test
    fun countsSheet() {
        compose.showSettingsPage(behavior(), "Mail behavior", "Sidebar", "Counts")
        compose.screenshot("settings/sidebar_counts_sheet")
    }

    @Test
    fun pinnedGrid() {
        compose.showSettingsPage(behavior(), "Mail behavior", "Sidebar", "Mailboxes and folders")
        compose.screenshot("settings/pinned_grid")
    }

    @Test
    fun pinnedRows() {
        val layout = SidebarLayout(mailboxes = MailboxStyle.Rows)
        compose.showSettingsPage(behavior(layout), "Mail behavior", "Sidebar", "Mailboxes and folders")
        compose.screenshot("settings/pinned_rows")
    }

    @Test
    fun pinnedStyleSheet() {
        compose.showSettingsPage(behavior(), "Mail behavior", "Sidebar", "Mailboxes and folders", "Show as")
        compose.screenshot("settings/pinned_style_sheet")
    }
}
