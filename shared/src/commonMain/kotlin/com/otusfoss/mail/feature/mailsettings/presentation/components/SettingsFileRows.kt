package com.otusfoss.mail.feature.mailsettings.presentation.components

import com.otusfoss.core.designsystem.resources.Res
import com.otusfoss.core.designsystem.resources.symbol_download
import com.otusfoss.core.designsystem.resources.symbol_upload
import com.otusfoss.core.settings.presentation.components.ActionRowSpec
import com.otusfoss.mail.feature.mailsettings.presentation.SettingsFileState

/** Saving the settings to a file and reading them from one, which [ImportSettingsSheet] confirms. */
internal fun settingsFileRows(state: SettingsFileState): List<ActionRowSpec> =
    listOf(
        ActionRowSpec(
            "Export settings",
            state::export,
            "The file can contain addresses and folder names",
            Res.drawable.symbol_upload,
            keywords = SEARCH_WORDS,
        ),
        ActionRowSpec(
            IMPORT_SETTINGS_TITLE,
            state::pick,
            icon = Res.drawable.symbol_download,
            keywords = SEARCH_WORDS,
        ),
    )

internal const val IMPORT_SETTINGS_TITLE = "Import settings"

private val SEARCH_WORDS = listOf("Backup", "Transfer", "JSON")
