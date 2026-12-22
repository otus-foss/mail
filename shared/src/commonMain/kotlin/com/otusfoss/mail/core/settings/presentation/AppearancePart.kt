package com.otusfoss.mail.core.settings.presentation

import com.otusfoss.core.designsystem.theme.colors.ThemeBase
import com.otusfoss.core.designsystem.theme.colors.ThemeChoice
import com.otusfoss.core.settings.presentation.StoredChoiceState
import com.otusfoss.core.settings.presentation.ThemeSettingsState
import com.otusfoss.mail.core.settingsfile.domain.FileIds
import com.otusfoss.mail.core.settingsfile.domain.ImportTarget
import com.otusfoss.mail.core.settingsfile.domain.SettingsChange
import com.otusfoss.mail.core.settingsfile.domain.SettingsImportMode
import com.otusfoss.mail.core.settingsfile.domain.SettingsPart
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/**
 * The settings file's Appearance section: the [theme] with the user's own themes, and [choices],
 * the other looks by their key in the file.
 */
class AppearancePart(
    private val theme: ThemeSettingsState,
    private val choices: Map<String, StoredChoiceState<*>>,
) : SettingsPart {
    override val key = "appearance"
    override val title = "Appearance"

    override fun export(ids: FileIds): JsonObject =
        JsonObject((mapOf(THEME to theme) + choices).mapValues { (_, choice) -> JsonPrimitive(choice.text) })

    override fun changes(
        saved: JsonObject,
        target: ImportTarget,
    ): List<SettingsChange> {
        val themes =
            saved
                .text(
                    THEME,
                )?.takeIf(::namesTheme)
                ?.let(theme::parse)
                ?.let { theme.choice.taking(it, target.mode) }
        return listOfNotNull(themes?.let { theme.selecting(it) }) +
            choices.mapNotNull { (key, choice) -> saved.text(key)?.let { choice.reading(it) } }
    }
}

private fun JsonObject.text(key: String): String? = (get(key) as? JsonPrimitive)?.takeIf { it.isString }?.content

/** Text that starts with no known theme reads as the default one, which would drop the themes here. */
private fun namesTheme(text: String): Boolean =
    ThemeBase.entries.any { it.name.equals(text.substringBefore(' '), ignoreCase = true) }

private fun <T> StoredChoiceState<T>.reading(text: String): SettingsChange? = parse(text)?.let { selecting(it) }

private fun <T> StoredChoiceState<T>.selecting(next: T) =
    SettingsChange {
        val before = value
        select(next)
        val undo = { select(before) }
        undo
    }

/**
 * The file's theme, with its own themes next to the ones here, or in their place. A theme that is
 * already here is not added twice, and an added one gets a number that is free here.
 */
private fun ThemeChoice.taking(
    file: ThemeChoice,
    mode: SettingsImportMode,
): ThemeChoice {
    require(file.customThemes.size <= MAX_CUSTOM_THEMES)
    if (mode == SettingsImportMode.Replace) return file
    val here = customThemes.associateBy { it.copy(id = 0) }
    val (known, new) = file.customThemes.partition { it.copy(id = 0) in here }
    val free = (customThemes.maxOfOrNull { it.id } ?: 0) + 1
    val added = new.mapIndexed { index, theme -> theme.id to theme.copy(id = free + index) }.toMap()
    val ids =
        known.associate { it.id to here.getValue(it.copy(id = 0)).id } + added.mapValues { (_, theme) -> theme.id }
    return file.copy(customThemes = customThemes + added.values, customId = ids[file.customId])
}

private const val THEME = "theme"

/** The Theme page draws a card for each. */
private const val MAX_CUSTOM_THEMES = 100
