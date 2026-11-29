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
import com.otusfoss.mail.feature.folders.domain.RuleAvailability
import com.otusfoss.mail.feature.folders.presentation.FolderRulesState
import com.otusfoss.mail.feature.folders.presentation.RuleDraft
import com.otusfoss.mail.feature.folders.presentation.components.FolderChoice
import com.otusfoss.mail.feature.folders.presentation.components.OpenRule
import com.otusfoss.mail.feature.folders.presentation.components.RuleEditorHost
import com.otusfoss.mail.feature.folders.presentation.components.RuleList
import com.otusfoss.mail.feature.folders.presentation.components.RulesReplaceDialog
import com.otusfoss.mail.feature.folders.presentation.message

/**
 * Settings › Rules: each account's rules in one list. Each rule runs where its parts can: the
 * server files and marks mail as it arrives, and this phone decides its alerts; a tag says which.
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
            if (several) {
                SettingsSection(account.accountName) { RuleList(account.mailRules, folders, RuleDraft(), onOpen) }
            } else {
                RuleList(account.mailRules, folders, RuleDraft(), onOpen)
            }
        }
    }
}
