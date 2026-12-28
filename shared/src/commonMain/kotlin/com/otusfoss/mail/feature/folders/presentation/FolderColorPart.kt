package com.otusfoss.mail.feature.folders.presentation

import com.otusfoss.core.designsystem.theme.colors.FolderColor
import com.otusfoss.mail.core.mailbox.FolderKey
import com.otusfoss.mail.core.settingsfile.domain.FileIds
import com.otusfoss.mail.core.settingsfile.domain.ImportTarget
import com.otusfoss.mail.core.settingsfile.domain.SettingsChange
import com.otusfoss.mail.core.settingsfile.domain.SettingsPart
import com.otusfoss.mail.feature.folders.domain.FolderColors
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/**
 * The settings file's section of folder colors: a color name by the folder's id in the file, a
 * colon, and its account's. A folder that no account here has loses its color.
 */
class FolderColorPart(
    private val state: FolderColorsState,
) : SettingsPart {
    override val key = "folder_colors"
    override val title = "Folder colors"

    override fun export(ids: FileIds): JsonObject? =
        state.colors.names
            .mapNotNull { (folder, color) -> ids.folder(folder)?.let { it.storageValue to JsonPrimitive(color) } }
            .takeIf { it.isNotEmpty() }
            ?.let { JsonObject(it.toMap()) }

    override fun changes(
        saved: JsonObject,
        target: ImportTarget,
    ): List<SettingsChange> {
        val entries =
            saved.mapNotNull { (folder, color) ->
                val name = (color as? JsonPrimitive)?.content.takeIf { FolderColor.named(it) != FolderColor.Default }
                FolderKey.fromStorageValue(folder)?.let(target::folder)?.let { it to name }
            }
        val colors = entries.mapNotNull { (folder, name) -> name?.let { folder to it } }.toMap()
        // A color this version does not know keeps the one here.
        val unread = entries.filter { (_, name) -> name == null }.map { it.first }.toSet()
        return listOf(
            SettingsChange {
                val before = state.colors
                state.update(onlyStored = true) { here ->
                    val kept = target.kept(here.names, FolderKey::accountId) + here.names.filterKeys { it in unread }
                    FolderColors(kept + colors)
                }
                val undo = { state.update { before } }
                undo
            },
        )
    }
}
