package com.otusfoss.mail

import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performTextReplacement
import com.otusfoss.core.designsystem.theme.colors.ThemeBase
import com.otusfoss.core.designsystem.theme.colors.ThemeChoice
import com.otusfoss.core.settings.presentation.ThemeSettingsState
import com.otusfoss.core.storage.inMemoryChoice
import com.otusfoss.mail.app.SharedSettings
import com.otusfoss.mail.core.settings.domain.InboxPill
import com.otusfoss.mail.core.settings.domain.SidebarPin
import com.otusfoss.mail.feature.inbox.domain.SavedView
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class ViewPillsScreenshotTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

    @Test
    fun light() = showPills(ThemeBase.Light)

    @Test
    fun black() = showPills(ThemeBase.Black)

    private fun showPills(theme: ThemeBase) {
        val orders = SavedViewScene.orders
        val scene = SavedViewScene(compose, orders, SavedView("travel", "Travel", query = "flight"))
        scene.behavior.updateSidebar { it.copy(startPage = SidebarPin.Inbox) }
        scene.behavior.updateList { it.copy(pills = listOf(InboxPill.Filter.Unread, InboxPill.View(orders.id))) }
        val choice = ThemeSettingsState(inMemoryChoice()).apply { select(ThemeChoice(theme)) }
        scene.show(SharedSettings(theme = choice))
        val suffix = theme.name.lowercase()
        compose.screenshot("views/pills_$suffix")
        compose.onNodeWithText(orders.name).clickWithoutTouch()
        compose.waitForText("Order shipped")
        compose.screenshot("views/selected_$suffix")
        compose.onNodeWithText(orders.name).clickWithoutTouch()
        compose.waitForText("Search mail")
        scene.openFilters()
        scene.tap("Edit pills")
        compose.screenshot("views/choices_$suffix")
        compose.onNodeWithText("Done").clickWithoutTouch()
        compose.filterTab("Unread").clickWithoutTouch()
        scene.tap("Save view")
        compose.onNode(hasSetTextAction() and hasText("Unread")).performTextReplacement("Catch up")
        compose.onNodeWithText("Pin to Inbox").clickWithoutTouch()
        compose.screenshot("views/pin_$suffix")
    }
}
