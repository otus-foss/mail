package com.otusfoss.mail.feature.mailsettings.presentation

import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.listSaver
import com.otusfoss.mail.core.settingsfile.domain.SettingsFile
import com.otusfoss.mail.core.settingsfile.domain.SettingsFileProblem
import com.otusfoss.mail.core.settingsfile.domain.SettingsImportMode

/** What the import sheet shows for a picked file. */
sealed interface SettingsImport {
    /** The file cannot be imported, because of [problem]. */
    data class Refused(
        val problem: SettingsFileProblem,
    ) : SettingsImport

    /**
     * What the file holds, by [contents], before anything changes. [choices] is what the user
     * confirms.
     */
    data class Preview(
        val file: SettingsFile,
        val contents: List<String>,
        val choices: ImportChoices,
    ) : SettingsImport
}

/**
 * What of an import survives a recreated screen: the picked file's [name] and [text], [logins], the
 * account here for each account of the file, and the [mode].
 */
data class ImportChoices(
    val name: String,
    val text: String,
    val logins: Map<String, String>,
    val mode: SettingsImportMode = SettingsImportMode.Merge,
)

/**
 * Android stops an app that saves too much screen state, so a file far longer than an export is
 * not kept. The sheet then closes with the screen, and nothing has changed.
 */
val ImportChoicesSaver: Saver<ImportChoices?, Any> =
    listSaver(
        save = { choices ->
            choices
                ?.takeIf { it.text.length <= MAX_SAVED_TEXT }
                ?.let {
                    listOf(it.name, it.text, it.mode.name) +
                        it.logins.flatMap { (id, login) ->
                            listOf(id, login)
                        }
                }.orEmpty()
        },
        restore = { saved ->
            ImportChoices(
                saved[0],
                saved[1],
                saved.drop(SAVED_LOGINS_AT).chunked(2).associate { (id, login) -> id to login },
                SettingsImportMode.valueOf(saved[2]),
            )
        },
    )

private const val MAX_SAVED_TEXT = 64 * 1024
private const val SAVED_LOGINS_AT = 3
