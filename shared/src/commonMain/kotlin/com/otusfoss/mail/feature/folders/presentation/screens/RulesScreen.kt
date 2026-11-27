package com.otusfoss.mail.feature.folders.presentation.screens

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.otusfoss.core.designsystem.shared.pages.components.PageNote
import com.otusfoss.core.designsystem.shared.pages.components.Subpage
import com.otusfoss.core.designsystem.shared.settings.components.SettingsSection
import com.otusfoss.mail.core.messages.domain.AddressBook
import com.otusfoss.mail.feature.folders.domain.AccountFolderRules
import com.otusfoss.mail.feature.folders.domain.NotifyLevel
import com.otusfoss.mail.feature.folders.domain.RuleAction
import com.otusfoss.mail.feature.folders.domain.RuleAvailability
import com.otusfoss.mail.feature.folders.domain.RulePhase
import com.otusfoss.mail.feature.folders.presentation.FolderRulesState
import com.otusfoss.mail.feature.folders.presentation.RuleDraft
import com.otusfoss.mail.feature.folders.presentation.components.FolderChoice
import com.otusfoss.mail.feature.folders.presentation.components.OpenRule
import com.otusfoss.mail.feature.folders.presentation.components.RuleEditorHost
import com.otusfoss.mail.feature.folders.presentation.components.RuleList
import com.otusfoss.mail.feature.folders.presentation.components.RulesReplaceDialog
import com.otusfoss.mail.feature.folders.presentation.message

/**
 * Settings › Rules: each account's rules in two sections, the ones its server runs when mail
 * arrives and the ones this phone runs before mail shows.
 */
@Composable
fun RulesScreen(
    rules: FolderRulesState,
    folders: (accountId: String) -> List<FolderChoice>,
    addressBook: AddressBook,
    onBack: () -> Unit,
) {
    var open by remember { mutableStateOf<OpenRule?>(null) }
    val several = rules.accounts.size > 1
    Subpage("Rules", onBack) {
        rules.notice?.let { PageNote(it) }
        if (rules.accounts.isEmpty()) PageNote(if (rules.loading) "Loading rules…" else "No accounts")
        rules.accounts.forEach { account ->
            AccountRules(account, several, folders(account.accountId)) { open = OpenRule(account.accountId, it) }
        }
    }
    open?.let { RuleEditorHost(it, rules, folders(it.accountId), addressBook) { open = null } }
    RulesReplaceDialog(rules)
}

@Composable
private fun AccountRules(
    account: AccountFolderRules,
    several: Boolean,
    folders: List<FolderChoice>,
    onOpen: (RuleDraft) -> Unit,
) {
    when (val availability = account.availability) {
        is RuleAvailability.Failed -> {
            SettingsSection(account.accountName) { PageNote(availability.reason.message()) }
        }

        RuleAvailability.RulesUnavailable -> {
            SettingsSection(account.accountName) { PageNote("This server doesn't run rules.") }
        }

        is RuleAvailability.Available -> {
            RulePhase.entries.forEach { phase ->
                SettingsSection(if (several) "${phase.title} · ${account.accountName}" else phase.title) {
                    RuleList(
                        account.mailRules.filter { it.phase == phase },
                        folders,
                        RuleDraft(actions = phase.firstActions),
                        onOpen,
                    )
                }
            }
        }
    }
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
