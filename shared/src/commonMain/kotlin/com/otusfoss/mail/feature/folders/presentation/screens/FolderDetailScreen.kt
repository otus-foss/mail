package com.otusfoss.mail.feature.folders.presentation.screens

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import com.otusfoss.core.designsystem.resources.Res
import com.otusfoss.core.designsystem.resources.symbol_filter_alt
import com.otusfoss.core.designsystem.shared.pages.components.PageNote
import com.otusfoss.core.designsystem.shared.pages.components.Subpage
import com.otusfoss.core.designsystem.shared.settings.components.SettingRow
import com.otusfoss.mail.core.mailbox.MailFolder
import com.otusfoss.mail.core.messages.domain.AddressBook
import com.otusfoss.mail.feature.folders.domain.RuleAction
import com.otusfoss.mail.feature.folders.domain.RuleAvailability
import com.otusfoss.mail.feature.folders.domain.scopeOf
import com.otusfoss.mail.feature.folders.presentation.FolderColorsState
import com.otusfoss.mail.feature.folders.presentation.FolderDialog
import com.otusfoss.mail.feature.folders.presentation.FolderRulesState
import com.otusfoss.mail.feature.folders.presentation.FoldersState
import com.otusfoss.mail.feature.folders.presentation.KnownAddress
import com.otusfoss.mail.feature.folders.presentation.RuleDraft
import com.otusfoss.mail.feature.folders.presentation.account
import com.otusfoss.mail.feature.folders.presentation.canMove
import com.otusfoss.mail.feature.folders.presentation.components.DeleteFolderRow
import com.otusfoss.mail.feature.folders.presentation.components.FolderColorRow
import com.otusfoss.mail.feature.folders.presentation.components.FolderDialogs
import com.otusfoss.mail.feature.folders.presentation.components.FolderNameRow
import com.otusfoss.mail.feature.folders.presentation.components.FolderNotifyRow
import com.otusfoss.mail.feature.folders.presentation.components.FolderParentRow
import com.otusfoss.mail.feature.folders.presentation.components.OpenRule
import com.otusfoss.mail.feature.folders.presentation.components.RuleEditorHost
import com.otusfoss.mail.feature.folders.presentation.components.RuleList
import com.otusfoss.mail.feature.folders.presentation.components.RulesReplaceDialog
import com.otusfoss.mail.feature.folders.presentation.components.folderActions
import com.otusfoss.mail.feature.folders.presentation.components.folderChoices
import com.otusfoss.mail.feature.folders.presentation.deletable
import com.otusfoss.mail.feature.folders.presentation.message
import com.otusfoss.mail.feature.folders.presentation.subfolderCount
import com.otusfoss.mail.feature.folders.presentation.summary

/** The state holders a folder page reads and changes. */
class FolderDetailStates(
    val folders: FoldersState,
    val colors: FolderColorsState,
    val rules: FolderRulesState,
    /** The people search the rule sheet suggests addresses from. */
    val addressBook: AddressBook,
)

/**
 * One folder's settings from Settings › Folders & rules: its counts, name, icon color, the rules that sort
 * new mail into it, and Delete once it is empty. A mailbox shared with the login has no color or
 * rules here: colors are for the login's own folders, and Sieve files only into those. [known]
 * holds the addresses of loaded mail for the Add rule sheet's suggestions.
 */
@Composable
fun FolderDetailScreen(
    folder: MailFolder,
    states: FolderDetailStates,
    known: List<KnownAddress>,
    onBack: () -> Unit,
) {
    val folders = states.folders
    val colors = states.colors
    val rules = states.rules
    var dialog by rememberSaveable(stateSaver = FolderDialog.Saver) { mutableStateOf<FolderDialog?>(null) }
    var openRule by remember { mutableStateOf<OpenRule?>(null) }
    val scope = folders.account(folder.accountId)?.scopeOf(folder)
    val subfolders = scope?.subfolderCount(folder) ?: 0
    val own = folder.sharedIn == null && folder.isCustom
    val id = folder.accountId
    Subpage(folder.name, onBack) {
        PageNote(folder.summary(subfolders))
        listOfNotNull(folders.notice, rules.notice).forEach { PageNote(it) }
        FolderNameRow(
            folder.name,
            { dialog = FolderDialog.Rename(id, folder.id) }.takeIf { folder.isCustom && folder.rights.mayRename },
        )
        if (own) {
            val account = folders.account(id)
            FolderParentRow(
                account?.folder(folder.parentId.orEmpty())?.name,
                { dialog = FolderDialog.Move(id, folder.id) }.takeIf { account?.canMove(folder) == true },
            )
        }
        if (own && colors.colorable(folder)) {
            FolderColorRow(colors.colors.of(folder)) { dialog = FolderDialog.Color(id, folder.id) }
        }
        if (folder.sharedIn == null) FolderNotifyRow(folder, rules)
        if (own) {
            FolderRules(folder, folders, colors, rules) { openRule = OpenRule(folder.accountId, it) }
        }
        DeleteFolderRow({ dialog = FolderDialog.Delete(id, folder.id) }.takeIf { folder.deletable(subfolders) })
    }
    FolderDetailDialogs(folder, states, known, dialog) { dialog = it }
    openRule?.let {
        RuleEditorHost(it, rules, folders.account(id).folderChoices(colors::colorOf), states.addressBook) {
            openRule =
                null
        }
    }
}

/** The rules that file into [folder], from Settings › Rules too, and Add rule with File into it set. */
@Composable
private fun FolderRules(
    folder: MailFolder,
    folders: FoldersState,
    colors: FolderColorsState,
    rules: FolderRulesState,
    onOpen: (RuleDraft) -> Unit,
) {
    val account = rules.account(folder.accountId)
    when (val availability = account?.availability) {
        is RuleAvailability.Available -> {
            SettingRow(
                "Rules",
                onClick = null,
                description = "New mail that matches goes here",
                icon = Res.drawable.symbol_filter_alt,
            )
            RuleList(
                account.mailRules.filter { rule -> rule.actions.any { it.filesInto(folder.id) } },
                folders.account(folder.accountId).folderChoices(colors::colorOf),
                RuleDraft(actions = listOf(RuleAction.FileInto(folder.id))),
                onOpen,
            )
        }

        is RuleAvailability.Failed -> {
            PageNote(availability.reason.message())
        }

        RuleAvailability.RulesUnavailable, null -> {}
    }
}

private fun RuleAction.filesInto(folderId: String): Boolean =
    (this as? RuleAction.FileInto)?.folderId == folderId || (this as? RuleAction.AlsoFile)?.folderId == folderId

/** The folder popups and the replace confirmation. */
@Composable
private fun FolderDetailDialogs(
    folder: MailFolder,
    states: FolderDetailStates,
    known: List<KnownAddress>,
    dialog: FolderDialog?,
    onDialog: (FolderDialog?) -> Unit,
) {
    dialog?.let { open ->
        val scope = states.folders.account(open.accountId)?.scopeOf(folder)
        FolderDialogs(open, scope, folderActions(states.folders, states.colors, states.rules) { known }, onDialog)
    }
    RulesReplaceDialog(states.rules)
}
