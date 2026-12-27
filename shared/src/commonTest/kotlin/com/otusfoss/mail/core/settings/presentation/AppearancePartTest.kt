package com.otusfoss.mail.core.settings.presentation

import com.otusfoss.core.designsystem.theme.brand.AppIconStyle
import com.otusfoss.core.designsystem.theme.colors.CustomTheme
import com.otusfoss.core.designsystem.theme.colors.ThemeBase
import com.otusfoss.core.designsystem.theme.colors.ThemeChoice
import com.otusfoss.core.settings.presentation.AppIconSettingsState
import com.otusfoss.core.settings.presentation.ThemeSettingsState
import com.otusfoss.core.storage.inMemoryChoice
import com.otusfoss.mail.core.settingsfile.domain.SettingsFile
import com.otusfoss.mail.core.settingsfile.domain.SettingsImportMode
import com.otusfoss.mail.testing.FileDevice
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class AppearancePartTest {
    private val device = FileDevice("device")
    private val dusk = CustomTheme(1, ThemeBase.Black, name = "Dusk")
    private val dawn = CustomTheme(1, ThemeBase.Light, name = "Dawn")

    private class Looks(
        choice: ThemeChoice = ThemeChoice(),
    ) {
        val theme = ThemeSettingsState(inMemoryChoice()).also { it.select(choice) }
        val icon = AppIconSettingsState(inMemoryChoice())
        val part = AppearancePart(theme, mapOf("app_icon" to icon))
    }

    private fun Looks.import(
        choice: ThemeChoice,
        mode: SettingsImportMode = SettingsImportMode.Merge,
    ): ThemeChoice {
        assertTrue(device.import(device.export(Looks(choice).part), part, mode = mode))
        return theme.choice
    }

    @Test
    fun theThemeAndTheOtherLooksCarryOver() {
        val old = Looks(ThemeChoice(ThemeBase.Black)).also { it.icon.select(AppIconStyle.entries.last()) }
        val new = Looks()
        assertTrue(device.import(device.export(old.part), new.part))
        assertEquals(ThemeBase.Black, new.theme.choice.base)
        assertEquals(AppIconStyle.entries.last(), new.icon.style)
    }

    @Test
    fun mergeAddsTheFilesThemesUnderFreeNumbers() {
        val chosen = ThemeChoice(customThemes = listOf(dusk), customId = 1)
        val merged = Looks(ThemeChoice(customThemes = listOf(dawn))).import(chosen)
        assertEquals(listOf(dawn, dusk.copy(id = 2)), merged.customThemes)
        assertEquals("Dusk", merged.customTheme?.name)
        assertEquals(merged, Looks(merged).import(chosen), "the same file again adds nothing")
    }

    @Test
    fun replaceTakesOnlyTheFilesThemes() {
        val chosen = ThemeChoice(customThemes = listOf(dusk), customId = 1)
        val replaced = Looks(ThemeChoice(customThemes = listOf(dawn))).import(chosen, SettingsImportMode.Replace)
        assertEquals(chosen, replaced)
    }

    @Test
    fun aThemeThisVersionDoesNotKnowKeepsTheOneHere() {
        val here = Looks(ThemeChoice(ThemeBase.Light, listOf(dawn)))
        val file = fileWith("neon #FF00FF")
        assertTrue(device.import(file, here.part, mode = SettingsImportMode.Replace))
        assertEquals(ThemeChoice(ThemeBase.Light, listOf(dawn)), here.theme.choice)
    }

    @Test
    fun moreThemesThanThePageCanShowFailTheImport() {
        val here = Looks()
        assertFalse(device.import(fileWith("black #FF00FF " + List(101) { "$it:black" }.joinToString(" ")), here.part))
        assertEquals(ThemeChoice(), here.theme.choice)
    }

    @Test
    fun aMergePastThePagesLimitFailsTheImport() {
        val full = ThemeChoice(customThemes = List(100) { CustomTheme(it + 1, ThemeBase.Black, name = "$it") })
        val here = Looks(full)
        val file = device.export(Looks(ThemeChoice(customThemes = listOf(dusk))).part)
        assertFalse(device.import(file, here.part))
        assertEquals(full, here.theme.choice)
    }

    private fun fileWith(theme: String) =
        SettingsFile(
            accounts = emptyList(),
            sections = mapOf("appearance" to JsonObject(mapOf("theme" to JsonPrimitive(theme)))),
        )
}
