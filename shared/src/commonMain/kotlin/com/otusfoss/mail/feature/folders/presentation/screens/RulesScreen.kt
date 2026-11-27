package com.otusfoss.mail.feature.folders.presentation.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.otusfoss.core.designsystem.mail.folders.components.AddRuleChip
import com.otusfoss.core.designsystem.shared.pages.components.PageNote
import com.otusfoss.core.designsystem.shared.pages.components.Subpage
import com.otusfoss.core.designsystem.shared.settings.components.SettingRow
import com.otusfoss.core.designsystem.shared.settings.components.SettingsSection
import com.otusfoss.core.designsystem.theme.tokens.layout.PageTokens
import com.otusfoss.mail.feature.folders.domain.AccountFolderRules
import com.otusfoss.mail.feature.folders.domain.MailRule
import com.otusfoss.mail.feature.folders.domain.NotifyLevel
import com.otusfoss.mail.feature.folders.domain.RuleAction
import com.otusfoss.mail.feature.folders.domain.RuleAvailability
import com.otusfoss.mail.feature.folders.domain.RulePhase
import com.otusfoss.mail.feature.folders.domain.folderRuleId
import com.otusfoss.mail.feature.folders.presentation.FolderRulesState
import com.otusfoss.mail.feature.folders.presentation.RuleDraft
import com.otusfoss.mail.feature.folders.presentation.chipLine
import com.otusfoss.mail.feature.folders.presentation.components.FolderChoice
import com.otusfoss.mail.feature.folders.presentation.components.RuleEditorSheet
import com.otusfoss.mail.feature.folders.presentation.components.RulesReplaceDialog
import com.otusfoss.mail.feature.folders.presentation.message
import com.otusfoss.mail.feature.folders.presentation.summary

/** The rule being edited: its account and draft. */
private class OpenRule(
    val accountId: String,
    val draft: RuleDraft,
)

/**
 * Settings › Rules: each account's rules in two sections, the ones its server runs when mail
 * arrives and the ones this phone runs before mail shows. A folder's own rule opens that folder's
 * page through [onOpenFolder], since its chips can hold groups this page does not edit.
 */
@Composable
fun RulesScreen(
    rules: FolderRulesState,
    folders: (accountId: String) -> List<FolderChoice>,
    onOpenFolder: (accountId: String, folderId: String) -> Unit,
    onBack: () -> Unit,
) {
    var open by remember { mutableStateOf<OpenRule?>(null) }
    val several = rules.accounts.size > 1
    Subpage("Rules", onBack) {
        rules.notice?.let { PageNote(it) }
        if (rules.accounts.isEmpty()) PageNote(if (rules.loading) "Loading rules…" else "No accounts")
        rules.accounts.forEach { account ->
            AccountRules(account, several, folders(account.accountId), onOpenFolder) {
                open =
                    OpenRule(account.accountId, it)
            }
        }
    }
    open?.let { editing ->
        val account = rules.account(editing.accountId)
        val others = account?.mailRules.orEmpty().filterNot { it.id == editing.draft.base?.id }
        RuleEditorSheet(
            editing.draft,
            others,
            folders(editing.accountId),
            onSave = { rule ->
                rules.submitRules(editing.accountId, onSaved = { open = null }) { list ->
                    list.filterNot {
                        it.id ==
                            rule.id
                    } +
                        rule
                }
            },
            onDelete =
                editing.draft.base?.let { base ->
                    { rules.submitRules(editing.accountId) { list -> list.filterNot { it.id == base.id } } }
                },
            onDismiss = { open = null },
        )
    }
    RulesReplaceDialog(rules)
}

@Composable
private fun AccountRules(
    account: AccountFolderRules,
    several: Boolean,
    folders: List<FolderChoice>,
    onOpenFolder: (accountId: String, folderId: String) -> Unit,
    onOpen: (RuleDraft) -> Unit,
) {
    val title = { section: String -> if (several) "$section · ${account.accountName}" else section }
    when (val availability = account.availability) {
        is RuleAvailability.Failed -> {
            SettingsSection(account.accountName) { PageNote(availability.reason.message()) }
        }

        RuleAvailability.RulesUnavailable -> {
            SettingsSection(account.accountName) { PageNote("This server doesn't run rules.") }
        }

        is RuleAvailability.Available -> {
            val names = { id: String -> folders.firstOrNull { it.id == id }?.path }
            RulePhase.entries.forEach { phase ->
                SettingsSection(title(phase.title)) {
                    account.mailRules
                        .filter { it.phase == phase }
                        .forEach { rule -> RuleRow(rule, names, { onOpenFolder(account.accountId, it) }, onOpen) }
                    Column(
                        Modifier.padding(horizontal = PageTokens.textInset),
                        verticalArrangement = Arrangement.spacedBy(PageTokens.rowGap),
                    ) {
                        AddRuleChip(
                            "Add rule",
                            { onOpen(RuleDraft(actions = phase.firstActions)) },
                            Modifier.fillMaxWidth(),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun RuleRow(
    rule: MailRule,
    names: (String) -> String?,
    onOpenFolder: (folderId: String) -> Unit,
    onOpen: (RuleDraft) -> Unit,
) {
    val folderId =
        (rule.actions.singleOrNull() as? RuleAction.FileInto)?.folderId?.takeIf {
            rule.id ==
                folderRuleId(
                    it,
                )
        }
    val draft = RuleDraft.of(rule)
    val conditions = rule.condition.summary(names)
    SettingRow(
        rule.actions.map { it.chipLine(names) }.summary(),
        onClick =
            when {
                folderId != null -> ({ onOpenFolder(folderId) })
                draft != null -> ({ onOpen(draft) })
                else -> null
            },
        description = if (rule.enabled) conditions else "Paused. $conditions",
    )
}

private val RulePhase.title: String
    get() =
        when (this) {
            RulePhase.Arrival -> "When mail arrives"
            RulePhase.Phone -> "On this phone"
        }

/** A new phone rule starts as a quiet notification, so the editor opens in the right phase. */
private val RulePhase.firstActions: List<RuleAction>
    get() =
        when (this) {
            RulePhase.Arrival -> emptyList()
            RulePhase.Phone -> listOf(RuleAction.Notify(NotifyLevel.Quiet))
        }
