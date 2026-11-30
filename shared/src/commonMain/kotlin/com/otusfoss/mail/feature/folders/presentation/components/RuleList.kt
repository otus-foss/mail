package com.otusfoss.mail.feature.folders.presentation.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.otusfoss.core.designsystem.mail.folders.components.AddRuleChip
import com.otusfoss.core.designsystem.mail.folders.components.RuleSummary
import com.otusfoss.core.designsystem.mail.folders.components.RuleTerm
import com.otusfoss.core.designsystem.resources.Res
import com.otusfoss.core.designsystem.resources.symbol_archive
import com.otusfoss.core.designsystem.resources.symbol_delete
import com.otusfoss.core.designsystem.resources.symbol_draft
import com.otusfoss.core.designsystem.resources.symbol_folder
import com.otusfoss.core.designsystem.resources.symbol_inbox
import com.otusfoss.core.designsystem.resources.symbol_report
import com.otusfoss.core.designsystem.resources.symbol_schedule_send
import com.otusfoss.core.designsystem.resources.symbol_send
import com.otusfoss.core.designsystem.theme.tokens.layout.PageTokens
import com.otusfoss.mail.core.mailbox.AccountFolders
import com.otusfoss.mail.core.mailbox.MailFolder
import com.otusfoss.mail.core.mailbox.MailboxRole
import com.otusfoss.mail.core.mailbox.folderTree
import com.otusfoss.mail.core.mailbox.pathText
import com.otusfoss.mail.core.messages.domain.AddressBook
import com.otusfoss.mail.feature.folders.domain.Condition
import com.otusfoss.mail.feature.folders.domain.MailRule
import com.otusfoss.mail.feature.folders.presentation.FolderNames
import com.otusfoss.mail.feature.folders.presentation.FolderRulesState
import com.otusfoss.mail.feature.folders.presentation.RuleDraft
import com.otusfoss.mail.feature.folders.presentation.chipLine
import com.otusfoss.mail.feature.folders.presentation.parts
import com.otusfoss.mail.feature.folders.presentation.site
import org.jetbrains.compose.resources.DrawableResource

/** The rule the editor has open: its account and draft. */
class OpenRule(
    val accountId: String,
    val draft: RuleDraft,
)

/** Every folder of the account by its path, with its role's icon and [colorOf]'s color, for the editor's choices. */
fun AccountFolders?.folderChoices(colorOf: (MailFolder) -> String?): List<FolderChoice> =
    this
        ?.let { folderTree(it.folders, it.readLaterId) }
        .orEmpty()
        .map { node ->
            FolderChoice(
                node.folder.id,
                node.folder.role?.title ?: node.path.pathText(),
                node.folder.role.icon,
                colorOf(node.folder),
            )
        }

/** The icon a folder shows in choices: its role's, or a plain folder. */
private val MailboxRole?.icon: DrawableResource
    get() =
        when (this) {
            MailboxRole.Inbox -> Res.drawable.symbol_inbox
            MailboxRole.Drafts -> Res.drawable.symbol_draft
            MailboxRole.Sent -> Res.drawable.symbol_send
            MailboxRole.Scheduled -> Res.drawable.symbol_schedule_send
            MailboxRole.Archive -> Res.drawable.symbol_archive
            MailboxRole.Junk -> Res.drawable.symbol_report
            MailboxRole.Trash -> Res.drawable.symbol_delete
            else -> Res.drawable.symbol_folder
        }

/**
 * [rules] as summaries, each saying what has to match and what then happens, then Add rule, which
 * opens a draft that starts as [newDraft]. A rule with groups inside groups shows but does not open.
 */
@Composable
internal fun RuleList(
    rules: List<MailRule>,
    folders: List<FolderChoice>,
    newDraft: RuleDraft,
    onOpen: (RuleDraft) -> Unit,
) {
    val names = { id: String -> folders.firstOrNull { it.id == id }?.path }
    if (rules.isNotEmpty()) {
        Column {
            rules.forEach { rule ->
                val draft = RuleDraft.of(rule)
                val top = rule.condition.parts
                RuleSummary(
                    (top ?: listOf(rule.condition)).map { it.term(names) },
                    any = rule.condition is Condition.AnyOf,
                    actions = rule.actions.map { it.chipLine(names) },
                    note = rule.site?.label,
                    onClick = draft?.let { { onOpen(it) } },
                )
            }
        }
    }
    Column(
        Modifier.padding(horizontal = PageTokens.textInset),
        verticalArrangement = Arrangement.spacedBy(PageTokens.rowGap),
    ) {
        AddRuleChip("Add rule", { onOpen(newDraft) }, Modifier.fillMaxWidth())
    }
}

/** [this] as a rule summary shows it: one test, or a group with its tests. */
private fun Condition.term(names: FolderNames): RuleTerm =
    parts?.let { tests -> RuleTerm.Group(tests.map { it.chipLine(names) }, any = this is Condition.AnyOf) }
        ?: RuleTerm.Test(chipLine(names))

/** The editor for [open], saving to and deleting from its account's rules. */
@Composable
internal fun RuleEditorHost(
    open: OpenRule,
    rules: FolderRulesState,
    folders: List<FolderChoice>,
    addressBook: AddressBook,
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
        OtherRules(others, rules.account(open.accountId)?.support?.maxForwards) { rule ->
            rules.check(open.accountId, rule, others)
        },
        folders,
        suggest = { query, show ->
            val found = addressBook.suggestions(open.accountId, query).also(show)
            show(addressBook.withAvatars(found))
        },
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
