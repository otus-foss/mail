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
import com.otusfoss.mail.feature.folders.presentation.FolderRulesState
import com.otusfoss.mail.feature.folders.presentation.RuleDraft
import com.otusfoss.mail.feature.folders.presentation.RuleFolders
import com.otusfoss.mail.feature.folders.presentation.chipLine
import com.otusfoss.mail.feature.folders.presentation.parts
import com.otusfoss.mail.feature.folders.presentation.site

/** The rule the editor has open: its account and draft. */
class OpenRule(
    val accountId: String,
    val draft: RuleDraft,
)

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
        Modifier.padding(horizontal = PageTokens.textInset),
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

/**
 * The editor for [open], saving to and deleting from its account's rules. It closes at once, since the
 * page shows what became of a save, such as a refusal, and a sheet that slid away cannot come back.
 */
@Composable
internal fun RuleEditorHost(
    open: OpenRule,
    rules: FolderRulesState,
    folders: RuleFolders,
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
            rules.submitRules(open.accountId) { list -> list.filterNot { it.id == rule.id } + rule }
            onClose()
        },
        onDelete =
            base?.let {
                {
                    rules.submitRules(open.accountId) { list -> list.filterNot { it.id == base.id } }
                    onClose()
                }
            },
        onDismiss = onClose,
    )
}
