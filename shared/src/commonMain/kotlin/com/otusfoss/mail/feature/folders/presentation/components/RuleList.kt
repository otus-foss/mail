package com.otusfoss.mail.feature.folders.presentation.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.otusfoss.core.designsystem.mail.folders.components.AddRuleChip
import com.otusfoss.core.designsystem.shared.settings.components.SettingRow
import com.otusfoss.core.designsystem.theme.tokens.layout.PageTokens
import com.otusfoss.mail.core.mailbox.AccountFolders
import com.otusfoss.mail.core.mailbox.folderTree
import com.otusfoss.mail.core.mailbox.pathText
import com.otusfoss.mail.feature.folders.domain.MailRule
import com.otusfoss.mail.feature.folders.presentation.FolderRulesState
import com.otusfoss.mail.feature.folders.presentation.RuleDraft
import com.otusfoss.mail.feature.folders.presentation.chipLine
import com.otusfoss.mail.feature.folders.presentation.summary

/** The rule the editor has open: its account and draft. */
class OpenRule(
    val accountId: String,
    val draft: RuleDraft,
)

/** Every folder of the account by its path, for the editor's folder choices. */
fun AccountFolders?.folderChoices(): List<FolderChoice> =
    this
        ?.let { folderTree(it.folders, it.readLaterId) }
        .orEmpty()
        .map { FolderChoice(it.folder.id, it.path.pathText()) }

/**
 * [rules] as rows, the actions as the title and the conditions below, then Add rule, which opens
 * a draft that starts as [newDraft]. A rule with nested groups shows but does not open.
 */
@Composable
internal fun RuleList(
    rules: List<MailRule>,
    folders: List<FolderChoice>,
    newDraft: RuleDraft,
    onOpen: (RuleDraft) -> Unit,
) {
    val names = { id: String -> folders.firstOrNull { it.id == id }?.path }
    rules.forEach { rule ->
        val draft = RuleDraft.of(rule)
        val conditions = rule.condition.summary(names)
        SettingRow(
            rule.actions.map { it.chipLine(names) }.summary(),
            onClick = draft?.let { { onOpen(it) } },
            description = if (rule.enabled) conditions else "Paused. $conditions",
        )
    }
    Column(
        Modifier.padding(horizontal = PageTokens.textInset),
        verticalArrangement = Arrangement.spacedBy(PageTokens.rowGap),
    ) {
        AddRuleChip("Add rule", { onOpen(newDraft) }, Modifier.fillMaxWidth())
    }
}

/** The editor for [open], saving to and deleting from its account's rules. */
@Composable
internal fun RuleEditorHost(
    open: OpenRule,
    rules: FolderRulesState,
    folders: List<FolderChoice>,
    onClose: () -> Unit,
) {
    val base = open.draft.base
    val others =
        rules
            .account(open.accountId)
            ?.mailRules
            .orEmpty()
            .filterNot { it.id == base?.id }
    RuleEditorSheet(
        open.draft,
        others,
        folders,
        onSave = { rule ->
            rules.submitRules(open.accountId, onSaved = { onClose() }) { list ->
                list.filterNot { it.id == rule.id } +
                    rule
            }
        },
        onDelete = base?.let { { rules.submitRules(open.accountId) { list -> list.filterNot { it.id == base.id } } } },
        onDismiss = onClose,
    )
}
