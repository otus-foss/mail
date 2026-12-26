package com.otusfoss.mail.feature.mailsettings.presentation.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import com.otusfoss.core.designsystem.resources.Res
import com.otusfoss.core.designsystem.resources.symbol_account_circle
import com.otusfoss.core.designsystem.shared.controls.components.SegmentedToggle
import com.otusfoss.core.designsystem.shared.controls.elements.ActionButton
import com.otusfoss.core.designsystem.shared.controls.elements.UiAction
import com.otusfoss.core.designsystem.shared.controls.elements.fadeEdges
import com.otusfoss.core.designsystem.shared.controls.elements.wideButtonSize
import com.otusfoss.core.designsystem.shared.overlays.components.SheetFrame
import com.otusfoss.core.designsystem.shared.overlays.elements.sheetBodyInset
import com.otusfoss.core.designsystem.shared.overlays.elements.sheetRowInset
import com.otusfoss.core.designsystem.shared.pages.components.PageNote
import com.otusfoss.core.designsystem.shared.selection.components.ChoiceOptions
import com.otusfoss.core.designsystem.shared.selection.components.ChoiceRow
import com.otusfoss.core.designsystem.shared.selection.components.ChoiceSheet
import com.otusfoss.core.designsystem.shared.settings.components.SettingPageRow
import com.otusfoss.core.designsystem.theme.colors.OtusColors
import com.otusfoss.core.designsystem.theme.tokens.layout.PageTokens
import com.otusfoss.core.designsystem.theme.tokens.overlays.SheetTokens
import com.otusfoss.mail.core.settingsfile.domain.FileAccount
import com.otusfoss.mail.core.settingsfile.domain.SettingsFileProblem
import com.otusfoss.mail.core.settingsfile.domain.SettingsImportMode
import com.otusfoss.mail.core.settingsfile.domain.mainAddress
import com.otusfoss.mail.feature.mailsettings.presentation.ImportChoicesSaver
import com.otusfoss.mail.feature.mailsettings.presentation.SettingsFileState
import com.otusfoss.mail.feature.mailsettings.presentation.SettingsImport

/**
 * Confirms a settings import, or says why the picked file cannot be imported. Nothing changes
 * before Import. The file and the choices come back after the screen is recreated.
 */
@Composable
internal fun ImportSettingsSheet(state: SettingsFileState) {
    var saved by rememberSaveable(stateSaver = ImportChoicesSaver) { mutableStateOf(null) }
    LaunchedEffect(state) {
        state.restore(saved)
        snapshotFlow { state.draft }.collect { saved = it }
    }
    val step = state.step ?: return
    var assigning by rememberSaveable { mutableStateOf<String?>(null) }
    SheetFrame(
        IMPORT_SETTINGS_TITLE,
        state::dismiss,
        done =
            when (step) {
                is SettingsImport.Refused -> UiAction("Done", onClick = state::dismiss)
                is SettingsImport.Preview -> UiAction("Cancel", onClick = state::dismiss)
            },
    ) {
        when (step) {
            is SettingsImport.Refused -> RefusedBody(step.problem)
            is SettingsImport.Preview -> PreviewBody(state, step) { assigning = it.id }
        }
    }
    // Beside the sheet, not in it: a page of the sheet would share its scrim, which drops the import.
    (step as? SettingsImport.Preview)
        ?.file
        ?.accounts
        ?.firstOrNull { it.id == assigning }
        ?.let { AccountSheet(state, it) { assigning = null } }
}

@Composable
private fun RefusedBody(problem: SettingsFileProblem) {
    Text(problem.message, Modifier.sheetBodyInset(), color = OtusColors.text2)
}

@Composable
private fun ColumnScope.PreviewBody(
    state: SettingsFileState,
    preview: SettingsImport.Preview,
    onAssign: (FileAccount) -> Unit,
) {
    val mode = preview.choices.mode
    val scroll = rememberScrollState()
    Column(
        Modifier
            .fillMaxWidth()
            .weight(1f, fill = false)
            .fadeEdges(scroll)
            .verticalScroll(scroll),
    ) {
        SmallText(preview.choices.name)
        SmallText(preview.contents.sentence(), OtusColors.text1)
        AccountRows(state, preview.file.accounts, onAssign)
        SegmentedToggle(
            SettingsImportMode.entries.map { it.name },
            mode.ordinal,
            { state.choose(SettingsImportMode.entries[it]) },
            Modifier.padding(horizontal = PageTokens.floatInset, vertical = SheetTokens.rowPadding),
        )
        SmallText(mode.note)
    }
    ActionButton(
        "Import",
        state::confirm,
        Modifier
            .padding(horizontal = PageTokens.floatInset)
            .padding(top = SheetTokens.gap, bottom = SheetTokens.inset)
            .wideButtonSize(),
        primary = true,
    )
}

@Composable
private fun SmallText(
    text: String,
    color: Color = OtusColors.text2,
) = Box(Modifier.sheetRowInset()) { PageNote(text, color) }

/** The accounts of the file, each with the account here that its settings go to. */
@Composable
private fun AccountRows(
    state: SettingsFileState,
    accounts: List<FileAccount>,
    onAssign: (FileAccount) -> Unit,
) {
    if (accounts.isEmpty()) return
    Column(Modifier.sheetRowInset()) {
        accounts.forEach { account ->
            val here = state.loginFor(account.id)?.mainAddress
            SettingPageRow(
                account.address,
                { onAssign(account) },
                description = here?.let { "Import to $it" } ?: DO_NOT_IMPORT,
                icon = Res.drawable.symbol_account_circle,
            )
        }
    }
}

/** Which account here gets the settings of the file's [account], or none. */
@Composable
private fun AccountSheet(
    state: SettingsFileState,
    account: FileAccount,
    onDismiss: () -> Unit,
) {
    ChoiceSheet(
        account.address,
        ChoiceOptions(state.connected + null, state.loginFor(account.id)),
        row = { ChoiceRow(it?.mainAddress ?: DO_NOT_IMPORT) },
        onSelect = { state.assign(account.id, it?.id) },
        onDismiss = onDismiss,
    )
}

private const val DO_NOT_IMPORT = "Don't import"

/** The kinds of settings as one sentence, such as "Appearance, inbox, folder colors". */
private fun List<String>.sentence(): String = joinToString().lowercase().replaceFirstChar(Char::uppercase)

private const val MERGE_NOTE = "Adds to your lists, such as folder colors. Other settings change to the file's."
private const val REPLACE_NOTE = "Your settings and lists, such as folder colors, change to the file's."

private val SettingsImportMode.note: String
    get() =
        when (this) {
            SettingsImportMode.Merge -> MERGE_NOTE
            SettingsImportMode.Replace -> REPLACE_NOTE
        }

private val SettingsFileProblem.message: String
    get() =
        when (this) {
            SettingsFileProblem.Unreadable -> "Otus Mail couldn't read this file."
            SettingsFileProblem.NotSettings -> "This isn't an Otus Mail settings file."
            SettingsFileProblem.TooLarge -> "This file is too large to be a settings file."
            SettingsFileProblem.Damaged -> "This settings file is damaged."
            SettingsFileProblem.Newer -> NEWER_FILE
        }

private const val NEWER_FILE =
    "This file comes from a newer version of Otus Mail. Update Otus Mail, then import it again."
