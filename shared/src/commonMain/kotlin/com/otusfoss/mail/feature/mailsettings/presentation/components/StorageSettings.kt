package com.otusfoss.mail.feature.mailsettings.presentation.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.saveable.rememberSaveable
import com.otusfoss.core.accounts.domain.ConnectedAccount
import com.otusfoss.core.designsystem.resources.Res
import com.otusfoss.core.designsystem.resources.symbol_smartphone
import com.otusfoss.core.designsystem.shared.selection.components.ChoiceOptions
import com.otusfoss.core.designsystem.shared.selection.components.ChoiceRow
import com.otusfoss.core.designsystem.shared.selection.components.ChoiceSheet
import com.otusfoss.core.settings.presentation.components.ChoiceRowSpec
import com.otusfoss.core.settings.presentation.components.PageRowSpec
import com.otusfoss.core.settings.presentation.components.SettingsSectionSpec
import com.otusfoss.mail.core.settings.domain.KeepMail
import com.otusfoss.mail.core.text.sizeText
import com.otusfoss.mail.feature.mailsettings.domain.StorageUse
import com.otusfoss.mail.feature.mailsettings.presentation.StorageState

/** The page's title, which the settings home and search also show. */
const val STORAGE_TITLE = "Storage"

/** The Mail behavior page's row that [open]s Storage, naming how long mail stays. */
fun storageRow(
    state: StorageState,
    accounts: List<ConnectedAccount>,
    open: (setting: String?) -> Unit,
): PageRowSpec =
    PageRowSpec(
        STORAGE_TITLE,
        open,
        value = keptSummary(accounts.map { state.keptFor(it.id) }),
        icon = Res.drawable.symbol_smartphone,
        keywords = listOf("Space", "Offline", "Cache", "Size", "Attachments"),
    ) { storageSettings(state, accounts) }

/**
 * Settings › Mail behavior › Storage: how long each account's mail stays on the device, over what
 * it takes there now. With one account the rows need no heading, since naming it says nothing.
 */
fun storageSettings(
    state: StorageState,
    accounts: List<ConnectedAccount>,
): List<SettingsSectionSpec> {
    val single = accounts.size == 1
    val rows =
        accounts.map { account ->
            keepRow(state, account.id, title = if (single) KEEP_TITLE else account.name)
        }
    return listOf(SettingsSectionSpec(KEEP_TITLE.takeUnless { single }, rows))
}

private fun keepRow(
    state: StorageState,
    loginId: String,
    title: String,
): ChoiceRowSpec =
    ChoiceRowSpec(
        title,
        state.keptFor(loginId).label,
        { KeepMailSheet(state, loginId, title, it) },
        KeepMail.entries.map { it.label },
        // A line is held for the sizes before they are known, so the rows do not move.
        description = state.use[loginId]?.summary ?: " ",
        keywords = listOf("Keep mail", "Delete old mail"),
    )

/**
 * Choosing applies at once. A shorter time trims when the sheet closes, so a slip can be taken back
 * while it is open; the next start trims in any case.
 */
@Composable
private fun KeepMailSheet(
    state: StorageState,
    loginId: String,
    title: String,
    onDismiss: () -> Unit,
) {
    val opened = rememberSaveable { state.keptFor(loginId) }
    ChoiceSheet(
        title,
        ChoiceOptions(KeepMail.entries, state.keptFor(loginId), KeepMail.Default),
        row = { ChoiceRow(it.label) },
        onSelect = { state.keep(loginId, it) },
        onDismiss = {
            if (state.keptFor(loginId) < opened) state.trimNow()
            onDismiss()
        },
    )
}

/** What the Storage row says: the time every account keeps, or that they differ. */
private fun keptSummary(kept: List<KeepMail>): String {
    val shared = kept.distinct().ifEmpty { listOf(KeepMail.Default) }.singleOrNull()
    return when (shared) {
        null -> "Differs by account"
        KeepMail.Everything -> "Keeps all mail"
        else -> "Keeps ${shared.label} of mail"
    }
}

private val KeepMail.label: String
    get() =
        when (this) {
            KeepMail.Month -> "30 days"
            KeepMail.Quarter -> "90 days"
            KeepMail.Year -> "1 year"
            KeepMail.Everything -> "Everything"
        }

private val StorageUse.summary: String
    get() = "Mail ${unbroken(mailBytes)} · Attachments ${unbroken(attachmentBytes)}"

/** A size whose unit never wraps away from its number, as large text would do. */
private fun unbroken(bytes: Long): String = sizeText(bytes).replace(' ', '\u00A0')

private const val KEEP_TITLE = "Keep mail for"
