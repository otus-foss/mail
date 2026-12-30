package com.otusfoss.mail.feature.mailsettings.presentation

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.otusfoss.core.accounts.domain.ConnectedAccount
import com.otusfoss.core.scheduling.CpuScheduler
import com.otusfoss.core.scheduling.WorkPriority
import com.otusfoss.mail.core.files.AttachmentFiles
import com.otusfoss.mail.core.files.FileExport
import com.otusfoss.mail.core.files.UploadException
import com.otusfoss.mail.core.files.UploadFailure
import com.otusfoss.mail.core.mailbox.AccountFolders
import com.otusfoss.mail.core.settingsfile.domain.FileIds
import com.otusfoss.mail.core.settingsfile.domain.ImportTarget
import com.otusfoss.mail.core.settingsfile.domain.MAX_SETTINGS_FILE_BYTES
import com.otusfoss.mail.core.settingsfile.domain.SettingsFile
import com.otusfoss.mail.core.settingsfile.domain.SettingsFileProblem
import com.otusfoss.mail.core.settingsfile.domain.SettingsFileRead
import com.otusfoss.mail.core.settingsfile.domain.SettingsImportMode
import com.otusfoss.mail.core.settingsfile.domain.SettingsPart
import com.otusfoss.mail.core.settingsfile.domain.encoded
import com.otusfoss.mail.core.settingsfile.domain.export
import com.otusfoss.mail.core.settingsfile.domain.foundIn
import com.otusfoss.mail.core.settingsfile.domain.import
import com.otusfoss.mail.core.settingsfile.domain.readSettingsFile
import com.otusfoss.mail.core.settingsfile.domain.suggestedLogins
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.coroutines.CoroutineContext

/**
 * The accounts here and their folders, which a settings file names by address and path; null
 * [folders] when the device cannot read them.
 */
class SettingsFileAccounts(
    val connected: () -> List<ConnectedAccount>,
    val folders: suspend () -> List<AccountFolders>?,
)

/** The system dialogs that open and save a settings file. */
class SettingsFileDialogs(
    val picker: AttachmentFiles,
    val saver: FileExport,
)

/**
 * Exports the settings of [parts] to a file and imports them from one. A picked file is read on
 * [parsing] and shows as [step]; only [confirm] changes settings. [notify] says how it went. The
 * work runs in [scope], which outlives the page, because the system dialogs cover it.
 */
class SettingsFileState(
    private val parts: List<SettingsPart>,
    private val accounts: SettingsFileAccounts,
    private val dialogs: SettingsFileDialogs,
    private val scope: CoroutineScope,
    private val notify: (String) -> Unit,
    private val parsing: CoroutineContext = CpuScheduler.shared.on(WorkPriority.High),
) {
    /** What the import sheet shows; null while it is closed. */
    var step: SettingsImport? by mutableStateOf(null)
        private set

    val connected: List<ConnectedAccount> get() = accounts.connected()

    /** The choices to save with the screen; [restore] opens the sheet with them again. */
    val draft: ImportChoices? get() = (step as? SettingsImport.Preview)?.choices

    fun export() {
        scope.launch {
            val folders = accounts.folders() ?: return@launch notify(EXPORT_FAILED)
            val file = parts.export(FileIds(connected, folders))
            when (dialogs.saver.export(FILE_NAME, file.encoded().encodeToByteArray())) {
                true -> notify("Settings exported")
                false -> notify(EXPORT_FAILED)
                null -> Unit
            }
        }
    }

    fun pick() {
        scope.launch {
            val picked = dialogs.picker.pick().firstOrNull() ?: return@launch
            step =
                try {
                    val text = picked.read(MAX_SETTINGS_FILE_BYTES).decodeToString()
                    preview(text) { file ->
                        ImportChoices(picked.name, text, file.accounts.suggestedLogins(connected))
                    }
                } catch (failure: UploadException) {
                    SettingsImport.Refused(failure.failure.problem)
                }
        }
    }

    /** Shows the sheet again as [saved] left it, after the screen was recreated. */
    suspend fun restore(saved: ImportChoices?) {
        if (step == null && saved != null) step = preview(saved.text) { saved }
    }

    private suspend fun preview(
        text: String,
        choices: (SettingsFile) -> ImportChoices,
    ): SettingsImport =
        when (val read = withContext(parsing) { readSettingsFile(text) }) {
            is SettingsFileRead.Refused -> {
                SettingsImport.Refused(read.problem)
            }

            is SettingsFileRead.Valid -> {
                val contents = parts.foundIn(read.file).map { it.title }.distinct()
                SettingsImport.Preview(read.file, contents, choices(read.file))
            }
        }

    /** The account here that the file's account [id] goes to; null when its settings are not imported. */
    fun loginFor(id: String): ConnectedAccount? =
        draft?.logins?.get(id)?.let { login -> connected.find { it.id == login } }

    /**
     * Sends the settings of the file's account [id] to [login], which no other one then goes to; null
     * leaves them out.
     */
    fun assign(
        id: String,
        login: String?,
    ) = choose { choices ->
        val others = choices.logins.filter { (other, taken) -> other != id && taken != login }
        choices.copy(logins = if (login == null) others else others + (id to login))
    }

    fun choose(mode: SettingsImportMode) = choose { it.copy(mode = mode) }

    private fun choose(change: (ImportChoices) -> ImportChoices) {
        val preview = step as? SettingsImport.Preview ?: return
        step = preview.copy(choices = change(preview.choices))
    }

    /** Imports the file as chosen and closes the sheet. A failure leaves every setting as it was. */
    fun confirm() {
        val preview = step as? SettingsImport.Preview ?: return
        dismiss()
        scope.launch {
            val folders = accounts.folders() ?: return@launch notify(IMPORT_FAILED)
            val here = connected.map { it.id }
            val logins = preview.choices.logins.filterValues { it in here }
            val done = parts.import(preview.file, ImportTarget(preview.file, logins, folders, preview.choices.mode))
            notify(if (done) "Settings imported" else IMPORT_FAILED)
        }
    }

    fun dismiss() {
        step = null
    }

    private companion object {
        const val FILE_NAME = "Otus Mail settings.json"
        const val EXPORT_FAILED = "Couldn't save the file"
        const val IMPORT_FAILED = "Couldn't import settings. Nothing changed."
    }
}

private val UploadFailure.problem: SettingsFileProblem
    get() =
        when (this) {
            UploadFailure.TooLarge -> SettingsFileProblem.TooLarge
            UploadFailure.Failed -> SettingsFileProblem.Unreadable
        }
