package com.otusfoss.mail

import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.otusfoss.core.designsystem.theme.colors.ThemeBase
import com.otusfoss.core.designsystem.theme.colors.ThemeChoice
import com.otusfoss.core.settings.presentation.ThemeSettingsState
import com.otusfoss.core.storage.inMemoryChoice
import com.otusfoss.mail.app.SharedSettings
import com.otusfoss.mail.core.settings.domain.MailboxStyle
import com.otusfoss.mail.feature.inbox.domain.SavedView
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Saved views, compared with src/test/screenshots/views: saving one, its page, sidebar row, and editor. */
@RunWith(RobolectricTestRunner::class)
class SavedViewsScreenshotTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

    @Test
    fun panelWithSaveView() {
        openPanelWithUnread()
        compose.screenshot("views/panel")
    }

    @Test
    fun saveSheet() {
        openPanelWithUnread().tap("Save view")
        compose.screenshot("views/save_sheet")
    }

    private fun openPanelWithUnread(): SavedViewScene =
        SavedViewScene(compose).also {
            it.show()
            it.openFilters()
            compose.filterTab("Unread").performClick()
        }

    @Test
    fun page() {
        SavedViewScene(compose, SavedViewScene.unread).show()
        compose.screenshot("views/page")
    }

    @Test
    fun pagePanel() {
        SavedViewScene(compose, SavedViewScene.unread).apply { show() }.openFilters()
        compose.screenshot("views/page_panel")
    }

    @Test
    fun sidebarGrid() {
        openSidebar(MailboxStyle.Grid)
        compose.screenshot("views/sidebar_grid")
    }

    @Test
    fun sidebarRows() {
        openSidebar(MailboxStyle.Rows)
        compose.screenshot("views/sidebar_rows")
    }

    private fun openSidebar(style: MailboxStyle) {
        val scene = SavedViewScene(compose, SavedViewScene.unread)
        scene.behavior.updateSidebar { it.copy(layout = it.layout.copy(mailboxes = style)) }
        scene.show()
        scene.openSidebar()
    }

    @Test
    fun editor() {
        openEditor()
        compose.screenshot("views/editor")
    }

    @Test
    fun editorInLight() {
        openEditor(theme = ThemeBase.Light)
        compose.screenshot("views/editor_light")
    }

    @Test
    fun editorInBlack() {
        openEditor(theme = ThemeBase.Black)
        compose.screenshot("views/editor_black")
    }

    /** A view that names a deleted folder and a removed account, scrolled to its end. */
    @Test
    fun editorWithMissingFolderAndAccount() {
        openEditor(SavedViewScene.missing).scrollEditorToEnd()
        compose.screenshot("views/editor_missing")
    }

    @Test
    fun editorWithLargeText() {
        openEditor(SavedViewScene.missing, fontScale = 2f).scrollEditorToEnd()
        compose.screenshot("views/editor_large_text")
    }

    @Test
    fun panelWithLargeText() {
        SavedViewScene(compose, SavedViewScene.unread).apply { show(fontScale = 2f) }.openFilters()
        compose.screenshot("views/page_panel_large_text")
    }

    @Test
    @Config(qualifiers = "+ar-ldrtl")
    fun editorRightToLeft() {
        openEditor()
        compose.screenshot("views/editor_rtl")
    }

    @Test
    fun deleteDialog() {
        openEditor().scrollEditorToEnd()
        compose.onNodeWithText("Delete view").performClick()
        compose.screenshot("views/delete_dialog")
    }

    private fun openEditor(
        view: SavedView = SavedViewScene.unread,
        theme: ThemeBase = ThemeBase.Otus,
        fontScale: Float = 1f,
    ): SavedViewScene {
        val choice = ThemeSettingsState(inMemoryChoice()).apply { select(ThemeChoice(theme)) }
        return SavedViewScene(compose, view).apply {
            show(SharedSettings(theme = choice), fontScale)
            openEditor()
        }
    }
}
