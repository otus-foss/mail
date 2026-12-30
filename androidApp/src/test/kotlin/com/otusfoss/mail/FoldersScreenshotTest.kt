package com.otusfoss.mail

import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import com.otusfoss.mail.app.App
import com.otusfoss.mail.core.settings.presentation.MailBehaviorState
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Settings › Folders & rules: a folder's quick actions and their sheets, the New folder sheet, and
 * a folder's page with its rules, color, and rule editor.
 */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w390dp-h844dp-xxhdpi")
class FoldersScreenshotTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()
    private val server =
        FakeFolderServer().apply {
            folders += """{"id": "t", "name": "Travel"}"""
            script = """# otus-rules-v1 {"rules":[{"id":"1","conditions":[$FROM_GRACE],"folder":"r"}]}"""
            scriptActive = true
        }

    @Test
    fun aFoldersQuickActionsAndTheirSheets() {
        openFolders()
        folderRow("Amazon").performTouchInput { longClick() }
        compose.waitForNode(hasContentDescription("Rename"))
        compose.screenshot("folders/quick_actions")
        compose.onNodeWithContentDescription("Rename").performClick()
        compose.waitForText("Rename Amazon")
        compose.screenshot("folders/rename_dialog")
    }

    @Test
    fun movingAFolderIntoAnother() {
        openFolders()
        folderRow("Travel").performTouchInput { longClick() }
        compose.onNodeWithContentDescription("Move into").performClick()
        compose.waitForNode(hasText("Receipts") and isSelectable())
        compose.screenshot("folders/parent_sheet")
    }

    @Test
    fun theNewFolderSheet() {
        openFolders()
        compose.onNode(hasContentDescription("New folder") and hasClickAction()).performClick()
        compose.onNodeWithContentDescription("Name").performTextInput("Projects")
        compose.screenshot("folders/new_folder_sheet")
    }

    @Test
    fun aFolderWithMailAndARule() {
        openFolder("Receipts")
        compose.waitForText("grace@example.org")
        compose.screenshot("folders/detail")
    }

    @Test
    fun anEmptyFolderCanBeDeleted() {
        openFolder("Travel")
        compose.onNode(hasText("Delete folder") and hasClickAction()).performScrollTo()
        compose.screenshot("folders/detail_empty")
    }

    @Test
    fun theColorSheet() {
        openFolder("Receipts")
        compose.onNode(hasText("Color") and hasClickAction()).performClick()
        compose.waitForNode(hasText("Green") and isSelectable())
        compose.screenshot("folders/color_sheet")
    }

    @Test
    fun theAddRuleSheet() {
        openFolder("Receipts")
        compose.onNodeWithText("Add rule").performScrollTo().performClick()
        compose.waitForText("New rule")
        compose.screenshot("folders/add_rule_sheet")
    }

    /** Signs in as Ada and opens Folders & rules once the mail and rules have loaded. */
    private fun openFolders() {
        compose.show { App(services = server.services(), behaviorState = MailBehaviorState()) }
        // Suggestions come from loaded mail.
        compose.waitForText("Welcome")
        compose.openSettings("Folders & rules")
        // The Rules row and the folders' rule chips come from the script, some time after the request for it.
        compose.waitForText("1 rule")
        compose.waitForNode(hasText("Amazon") and hasClickAction() and !isSelectable())
        compose.waitForIdle()
    }

    private fun openFolder(name: String) {
        openFolders()
        folderRow(name).performClick()
        compose.waitForText("Add rule")
        compose.waitForIdle()
    }

    private fun folderRow(name: String) = compose.onNode(hasText(name) and hasClickAction() and !isSelectable())

    private companion object {
        const val FROM_GRACE = """{"field":"from","operator":"is","value":"grace@example.org"}"""
    }
}
