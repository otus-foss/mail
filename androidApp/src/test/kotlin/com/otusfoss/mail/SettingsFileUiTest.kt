package com.otusfoss.mail

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import com.otusfoss.core.designsystem.theme.colors.ThemeBase
import com.otusfoss.core.designsystem.theme.colors.ThemeChoice
import com.otusfoss.mail.app.App
import com.otusfoss.mail.app.MailPickers
import com.otusfoss.mail.app.SharedSettings
import com.otusfoss.mail.core.files.PickedFile
import com.otusfoss.mail.core.settings.presentation.MailBehaviorState
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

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
        behavior.updateRead { it.copy(showQuotes = true) }
        compose.tapRow("Export settings")
        compose.waitForFile { disk != SETTINGS }
        behavior.updateRead { it.copy(showQuotes = false) }
        compose.tapRow("Import settings")
        compose.waitForFile { compose.sheetIsOpen() }
        assertFalse(behavior.behavior.read.showQuotes)
        compose.onNodeWithText("Import").performClick()
        compose.waitForFile { behavior.behavior.read.showQuotes }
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
    fun aTapOutsideTheAccountPickerKeepsTheImport() {
        openSheet()
        compose.onNodeWithText("Replace").performClick()
        compose.onNodeWithText("grace@example.org").performClick()
        compose.onNode(hasText("ada@example.org") and isSelectable()).performClick()
        // The scrim on top, near the top of the screen, above every sheet.
        compose
            .onAllNodes(hasContentDescription("Dismiss", substring = true))
            .onLast()
            .performTouchInput { click(topCenter + Offset(0f, 10f)) }
        compose.waitForIdle()
        compose.onNodeWithContentDescription("Done").assertDoesNotExist()
        compose.onNodeWithText("Replace").assertIsSelected()
        compose.onNode(hasText("grace@example.org") and hasText("Import to ada@example.org")).assertIsDisplayed()
    }

    @Test
    @Config(qualifiers = "w800dp-h360dp-land-mdpi")
    fun inLandscapeTheSheetFadesWhatItsEdgesHide() {
        openSheet()
        val body = compose.onNode(hasScrollAction() and hasAnyDescendant(hasText("Merge")))
        val range = body.fetchSemanticsNode().config[SemanticsProperties.VerticalScrollAxisRange]
        val hidden = range.maxValue().toInt()
        assertTrue("The sheet hides $hidden px", hidden > FADE * 2)
        // Between the ends both edges hide something, so nothing may reach either at full strength.
        (FADE..hidden - FADE step 5).forEach { at ->
            body.performSemanticsAction(SemanticsActions.ScrollBy) { it(0f, at - range.value()) }
            compose.waitForIdle()
            val pixels = body.captureToImage().toPixelMap()
            listOf(0, pixels.height - 1).forEach { row ->
                val shades = (0 until pixels.width).map { pixels[it, row].luminance() }
                assertTrue("Row $row is cut hard at $at", shades.max() - shades.min() < FAINT)
            }
        }
        compose.screenshot("settings/settings_file_landscape")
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

    private companion object {
        /** Core's edge fade, in px at mdpi. */
        const val FADE = 24

        /** The most two pixels of a faded edge may differ in luminance. */
        const val FAINT = 0.02f
    }
}
