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
import com.otusfoss.core.designsystem.theme.tokens.layout.PageTokens
import com.otusfoss.mail.core.messages.domain.AddressBook
import com.otusfoss.mail.feature.folders.domain.Condition
import com.otusfoss.mail.feature.folders.domain.MailRule
import com.otusfoss.mail.feature.folders.presentation.FolderNames
import com.otusfoss.mail.feature.folders.presentation.RuleDraft
import com.otusfoss.mail.feature.folders.presentation.RuleEditorState
import com.otusfoss.mail.feature.folders.presentation.RuleFolders
import com.otusfoss.mail.feature.folders.presentation.account
import com.otusfoss.mail.feature.folders.presentation.chipLine
import com.otusfoss.mail.feature.folders.presentation.parts
import com.otusfoss.mail.feature.folders.presentation.site

/**
 * [rules] as summaries, each saying what has to match and what then happens, then Add rule, which
 * opens a draft that starts as [newDraft]. A rule with groups inside groups shows but does not open.
 */
@Composable
internal fun RuleList(
    rules: List<MailRule>,
    names: FolderNames,
    newDraft: RuleDraft,
    onOpen: (RuleDraft) -> Unit,
) {
    Column(
        Modifier.padding(horizontal = PageTokens.floatInset - PageTokens.pageInset),
        verticalArrangement = Arrangement.spacedBy(PageTokens.rowGap),
    ) {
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
        AddRuleChip("Add rule", { onOpen(newDraft) }, Modifier.fillMaxWidth())
    }
}

/** [this] as a rule summary shows it: one test, or a group with its tests. */
private fun Condition.term(names: FolderNames): RuleTerm =
    parts?.let { tests -> RuleTerm.Group(tests.map { it.chipLine(names) }, any = this is Condition.AnyOf) }
        ?: RuleTerm.Test(chipLine(names))

/** The sheet for the rule [editor] has open, if any, with its account's [folders]. */
@Composable
internal fun RuleEditorHost(
    editor: RuleEditorState,
    folders: (accountId: String) -> RuleFolders,
    addressBook: AddressBook,
) {
    val open = editor.open ?: return
    val rules = editor.rules
    val account = rules.account(open.accountId)
    val base = open.draft.base
    val others = account?.mailRules.orEmpty().filterNot { it.id == base?.id }
    RuleEditorSheet(
        open,
        OtherRules(
            others,
            account?.support?.maxForwards,
            check = { rules.check(open.accountId, it, others) },
            existingCount = { folderId, rule -> rules.existingCount(open.accountId, folderId, rule) },
        ),
        folders(open.accountId),
        suggest = { query, show ->
            val found = addressBook.suggestions(open.accountId, query).also(show)
            show(addressBook.withAvatars(found))
        },
        onSave = editor::save,
        onDelete = base?.let { editor::delete },
        onDismiss = editor::close,
    )
}
