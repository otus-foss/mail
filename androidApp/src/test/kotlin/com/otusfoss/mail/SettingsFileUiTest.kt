package com.otusfoss.mail

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.otusfoss.core.designsystem.theme.colors.ThemeBase
import com.otusfoss.core.designsystem.theme.colors.ThemeChoice
import com.otusfoss.mail.app.App
import com.otusfoss.mail.app.MailPickers
import com.otusfoss.mail.app.SharedSettings
import com.otusfoss.mail.core.files.PickedFile
import com.otusfoss.mail.core.settings.presentation.MailBehaviorState
import org.junit.Assert.assertFalse
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Settings › Privacy & security › Export settings and Import settings, over the whole app. */
@RunWith(RobolectricTestRunner::class)
class SettingsFileUiTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()
    private val behavior = MailBehaviorState()
    private val settings = SharedSettings()
    private var disk = SETTINGS
    private val pickers =
        MailPickers(
            attachmentFiles = { listOf(PickedFile("Otus Mail settings.json", "", 0) { disk.encodeToByteArray() }) },
            fileExport = { _, bytes ->
                disk = bytes.decodeToString()
                true
            },
        )
    private val services = FakeFolderServer().services(pickers = pickers)

    private fun openPrivacy(theme: ThemeBase = ThemeBase.Otus) {
        settings.theme.select(ThemeChoice(theme))
        compose.show { App(settings, services, behavior) }
        compose.openSettings()
        compose.tapRow("Privacy & security")
    }

    private fun openSheet(theme: ThemeBase = ThemeBase.Otus) {
        openPrivacy(theme)
        compose.tapRow("Import settings")
        compose.waitForFile { compose.sheetIsOpen() }
    }

    @Test
    fun theRowsEndThePrivacyPage() {
        openPrivacy()
        compose.onNodeWithText("Import settings").performScrollTo()
        compose.onNodeWithText("The file can contain addresses and folder names").assertIsDisplayed()
        compose.screenshot("settings/settings_file_rows")
    }

    @Test
    fun anExportedFileImportsAgain() {
        openPrivacy()
        behavior.updateRead { it.copy(zen = true) }
        compose.tapRow("Export settings")
        compose.waitForFile { disk != SETTINGS }
        behavior.updateRead { it.copy(zen = false) }
        compose.tapRow("Import settings")
        compose.waitForFile { compose.sheetIsOpen() }
        assertFalse(behavior.behavior.read.zen)
        compose.onNodeWithText("Import").performClick()
        compose.waitForFile { behavior.behavior.read.zen }
    }

    @Test
    fun theSheetInTheOtusTheme() = shootSheet(ThemeBase.Otus)

    @Test
    fun theSheetInTheLightTheme() = shootSheet(ThemeBase.Light)

    @Test
    fun theSheetInTheBlackTheme() = shootSheet(ThemeBase.Black)

    private fun shootSheet(theme: ThemeBase) {
        openSheet(theme)
        compose.onNodeWithText("Import to ada@example.org").assertIsDisplayed()
        compose.onNodeWithText("Don't import").assertIsDisplayed()
        compose.screenshot("settings/settings_file_sheet_${theme.name.lowercase()}")
    }

    @Test
    fun anAccountOfTheFileGoesWhereTheUserSays() {
        openSheet()
        compose.onNodeWithText("grace@example.org").performClick()
        compose.screenshot("settings/settings_file_account")
        compose.onNode(hasText("ada@example.org") and isSelectable()).performClick()
        compose.onNodeWithContentDescription("Done").performClick()
        compose.waitForIdle()
        // Grace's settings took Ada's account, so Ada's in the file go nowhere.
        compose.onNode(hasText("grace@example.org") and hasText("Import to ada@example.org")).assertIsDisplayed()
        compose.onNode(hasText("ada@example.org") and hasText("Don't import")).assertIsDisplayed()
    }

    @Test
    fun aFileFromANewerVersionIsRefused() {
        disk = SETTINGS.replace("\"version\": 1", "\"version\": 2")
        openPrivacy()
        compose.tapRow("Import settings")
        compose.waitForFile { compose.sheetIsOpen() }
        compose
            .onNodeWithText(
                "This file comes from a newer version of Otus Mail. Update Otus Mail, then import it again.",
            ).assertIsDisplayed()
        compose.onNodeWithText("Import").assertDoesNotExist()
        compose.screenshot("settings/settings_file_refused")
        compose.onNodeWithContentDescription("Close").performClick()
        compose.waitForFile { !compose.sheetIsOpen() }
    }
}
