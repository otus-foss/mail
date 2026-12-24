package com.otusfoss.mail.feature.folders.presentation.screens

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.otusfoss.core.designsystem.mail.folders.components.RuleChipLine
import com.otusfoss.core.designsystem.resources.Res
import com.otusfoss.core.designsystem.resources.symbol_add
import com.otusfoss.core.designsystem.resources.symbol_auto_filter
import com.otusfoss.core.designsystem.shared.actionbar.elements.BarIconButton
import com.otusfoss.core.designsystem.shared.pages.components.PageNote
import com.otusfoss.core.designsystem.shared.pages.components.Subpage
import com.otusfoss.core.designsystem.shared.rows.components.TrailingIcons
import com.otusfoss.core.designsystem.shared.settings.components.SettingRow
import com.otusfoss.mail.core.mailbox.AccountFolders
import com.otusfoss.mail.core.mailbox.MailFolder
import com.otusfoss.mail.feature.folders.domain.canCreateIn
import com.otusfoss.mail.feature.folders.domain.placeableChildren
import com.otusfoss.mail.feature.folders.domain.scopeOf
import com.otusfoss.mail.feature.folders.domain.sharedPlacements
import com.otusfoss.mail.feature.folders.presentation.FolderColorsState
import com.otusfoss.mail.feature.folders.presentation.FolderDialog
import com.otusfoss.mail.feature.folders.presentation.FolderListRow
import com.otusfoss.mail.feature.folders.presentation.FolderRulesState
import com.otusfoss.mail.feature.folders.presentation.FoldersState
import com.otusfoss.mail.feature.folders.presentation.KnownAddress
import com.otusfoss.mail.feature.folders.presentation.account
import com.otusfoss.mail.feature.folders.presentation.chipTexts
import com.otusfoss.mail.feature.folders.presentation.components.AccountFolderGroup
import com.otusfoss.mail.feature.folders.presentation.components.FolderAccountPicker
import com.otusfoss.mail.feature.folders.presentation.components.FolderDialogs
import com.otusfoss.mail.feature.folders.presentation.components.FolderListActions
import com.otusfoss.mail.feature.folders.presentation.components.FolderReorderTree
import com.otusfoss.mail.feature.folders.presentation.components.RulesReplaceDialog
import com.otusfoss.mail.feature.folders.presentation.components.chipLine
import com.otusfoss.mail.feature.folders.presentation.components.folderActions
import com.otusfoss.mail.feature.folders.presentation.components.folderMenu
import com.otusfoss.mail.feature.folders.presentation.folderRows
import com.otusfoss.mail.feature.folders.presentation.message
import com.otusfoss.mail.feature.folders.presentation.placement
import com.otusfoss.mail.feature.folders.presentation.rules

/**
 * Settings › Folders & rules: every account's folders as trees, or one account's when the picker
 * chooses it. Tapping a folder opens its settings through [onOpenFolder];
 * holding one opens its quick actions, and its handle drags it. Each folder shows its [rules], and a
 * new one can start with some, suggesting an account's [known] addresses.
 */
@Composable
fun FoldersScreen(
    state: FoldersState,
    colors: FolderColorsState,
    rules: FolderRulesState,
    known: (accountId: String) -> List<KnownAddress>,
    onBack: () -> Unit,
    onOpenRules: () -> Unit,
    onOpenFolder: (MailFolder) -> Unit,
) {
    var dialog by rememberSaveable(stateSaver = FolderDialog.Saver) { mutableStateOf<FolderDialog?>(null) }
    var chosen by rememberSaveable { mutableStateOf<String?>(null) }
    var collapsed by rememberSaveable(stateSaver = KeysSaver) { mutableStateOf(emptySet<String>()) }
    LaunchedEffect(Unit) { state.refresh() }
    val accounts = state.accounts
    val one = accounts.singleOrNull() ?: accounts.firstOrNull { it.accountId == chosen }
    val groups =
        remember(accounts, one) {
            val placements = sharedPlacements(accounts)
            (one?.let(::listOf) ?: accounts).map { it to it.folderRows(placements, allAccounts = one == null) }
        }
    val tree =
        FolderTreeState(
            collapsed,
            { collapsed = it },
            state.listActions(colors, rules::chipLines, onOpenFolder) {
                dialog =
                    it
            },
        )
    Subpage(
        FOLDERS_TITLE,
        onBack,
        chips =
            if (accounts.size > 1) {
                { FolderAccountPicker(accounts, one) { chosen = it } }
            } else {
                null
            },
    ) {
        listOfNotNull(state.notice, rules.notice).forEach { PageNote(it) }
        RulesRow(rules.accounts.sumOf { it.mailRules.size }, onOpenRules)
        if (accounts.isEmpty()) {
            PageNote(if (state.loading) "Loading folders…" else "Connect an account in Settings.")
        }
        val newFolder = { account: AccountFolders -> newFolderButton(account, state.busy) { dialog = it } }
        // With one account the hint holds its New folder button; each account's row holds it otherwise.
        if (accounts.isNotEmpty()) FolderHint(one?.let(newFolder))
        groups.forEach { (account, rows) ->
            val key = ACCOUNT_KEY + account.accountId
            if (one == null) {
                AccountFolderGroup(
                    account,
                    key !in collapsed,
                    { tree.toggle(key, it) },
                    newFolder(account),
                ) {
                    AccountFolders(account, rows, tree)
                }
            } else {
                AccountFolders(account, rows, tree)
            }
        }
    }
    dialog?.let { open ->
        FolderDialogs(open, state.account(open.accountId), folderActions(state, colors, rules, known)) { dialog = it }
    }
    RulesReplaceDialog(rules)
}

/**
 * [folder]'s rules as chip lines, first rule first. Sieve files mail only into the login's own
 * mailboxes, so a mailbox shared with it shows none.
 */
private fun FolderRulesState.chipLines(folder: MailFolder): List<RuleChipLine> =
    if (folder.sharedIn == null) rules(folder).mapNotNull { it.chipTexts().firstOrNull()?.chipLine() } else emptyList()

/** The collapsed rows and account groups by key, and what the folder rows do. */
private class FolderTreeState(
    val collapsed: Set<String>,
    val onCollapsedChange: (Set<String>) -> Unit,
    val actions: FolderListActions,
) {
    fun toggle(
        key: String,
        expanded: Boolean,
    ) = onCollapsedChange(if (expanded) collapsed - key else collapsed + key)
}

@Composable
private fun AccountFolders(
    account: AccountFolders,
    rows: List<FolderListRow>,
    tree: FolderTreeState,
) {
    account.failure?.let { PageNote(it.message()) }
    FolderReorderTree(rows, tree.collapsed, tree.onCollapsedChange, tree.actions)
}

/**
 * How to use the page, with the New folder [button] at its end when one account is shown, in the
 * same column as the folder rows' settings icons.
 */
@Composable
private fun FolderHint(button: (@Composable () -> Unit)?) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.weight(1f)) { PageNote("Drag to reorder.") }
        // The empty last slot stands where the folder rows have their drag handles.
        button?.let { TrailingIcons(first = it, last = {}) }
    }
}

/**
 * A plus that creates a top-level folder in [account], or null where the account can't take one.
 * While another change saves, it does nothing.
 */
private fun newFolderButton(
    account: AccountFolders,
    busy: Boolean,
    onDialog: (FolderDialog) -> Unit,
): (@Composable () -> Unit)? =
    if (account.failure == null && canCreateIn(account, null)) {
        {
            BarIconButton("New folder", Res.drawable.symbol_add, {
                onDialog(FolderDialog.Create(account.accountId, null))
            }, enabled = !busy)
        }
    } else {
        null
    }

private fun FoldersState.listActions(
    colors: FolderColorsState,
    rulesOf: (MailFolder) -> List<RuleChipLine>,
    onOpen: (MailFolder) -> Unit,
    onDialog: (FolderDialog) -> Unit,
) = FolderListActions(
    colorOf = colors::colorOf,
    rulesOf = rulesOf,
    placeable = { folder, parentId ->
        account(folder.accountId)
            ?.scopeOf(folder)
            ?.placeableChildren(parentId)
            .orEmpty()
    },
    canDrop = { placement(it.folder, it.parentId, it.index) != null },
    onDrop = { place(it.folder, it.parentId, it.index) },
    onOpen = onOpen,
    menuOf = { folder -> account(folder.accountId)?.folderMenu(folder, colors.colorable(folder), onDialog).orEmpty() },
)

private const val ACCOUNT_KEY = "account:"

private val KeysSaver = listSaver<Set<String>, String>(save = { it.toList() }, restore = { it.toSet() })

/** The page's title, which the settings home and search also show. */
const val FOLDERS_TITLE = "Folders & rules"

/** The row that opens Settings › Rules, with how many rules there are. */
@Composable
private fun RulesRow(
    count: Int,
    onOpen: () -> Unit,
) {
    SettingRow(
        "Rules",
        onOpen,
        description =
            when (count) {
                0 -> "Sort, mark, and quiet new mail"
                1 -> "1 rule"
                else -> "$count rules"
            },
        icon = Res.drawable.symbol_auto_filter,
    )
}
