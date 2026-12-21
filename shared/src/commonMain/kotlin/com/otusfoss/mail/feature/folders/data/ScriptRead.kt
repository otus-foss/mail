package com.otusfoss.mail.feature.folders.data

import com.otusfoss.mail.core.mail.MailAccount
import com.otusfoss.mail.core.mailbox.MailFolder
import com.otusfoss.mail.core.mailbox.MailboxRole
import com.otusfoss.mail.feature.folders.domain.AccountFolderRules
import com.otusfoss.mail.feature.folders.domain.RuleAvailability
import com.otusfoss.mail.feature.folders.domain.RuleFailure
import com.otusfoss.mail.feature.folders.domain.RuleScriptFacts
import com.otusfoss.mail.feature.folders.domain.RuleSupport
import com.otusfoss.mail.feature.folders.domain.folderRules

/** The scripts' [state], the folders, and where the rules live; no [plan] while a vacation reply runs. */
internal class ScriptRead(
    val state: String,
    val folders: List<MailFolder>,
    val plan: ScriptPlan?,
)

/** What the account's rules are, as the pages show them. */
internal fun ScriptRead.accountRules(
    account: MailAccount,
    availability: RuleAvailability.Available,
): AccountFolderRules {
    val loaded = AccountFolderRules(account.login.id, account.login.name, availability)
    return when {
        plan == null -> {
            loaded.copy(availability = RuleAvailability.Failed(RuleFailure.VacationActive))
        }

        plan.newer -> {
            loaded.copy(availability = RuleAvailability.Failed(RuleFailure.NewerVersion))
        }

        else -> {
            val rules = plan.mailRules(folders)
            loaded.copy(rules = rules.folderRules(), mailRules = rules, script = plan.facts(state))
        }
    }
}

private fun ScriptPlan.facts(state: String) =
    RuleScriptFacts(
        scriptId = target?.id,
        scriptName = target?.name ?: RULES_SCRIPT,
        active = target?.isActive == true,
        hasBlock = hasBlock,
        changedElsewhere = changedElsewhere,
        migrated = migrated,
        state = state,
    )

/** The script of [plan] with [rules] in its block, written for [zone]. */
internal fun ScriptRead.scriptWith(
    plan: ScriptPlan,
    rules: StoredRules,
    support: RuleSupport,
    zone: String,
): BuiltScript {
    val target = ArrivalTarget(mailboxPaths(folders), folders.firstOrNull { it.role == MailboxRole.Junk }?.id)
    val sieve = plan.withManaged(arrivalSieve(rules.rules.mapNotNull { it.rule }, target, support, zone))
    val block = encodeRulesBlock(rules.copy(zone = zone), sieve.lines)
    val bytes = plan.withBlock(block, requireLine(sieve.extensions)).encodeToByteArray()
    return when {
        sieve.unwritable.isNotEmpty() -> BuiltScript.Refused(RuleFailure.Unwritable)
        support.maxScriptBytes?.let { bytes.size > it } == true -> BuiltScript.Refused(RuleFailure.TooLarge)
        else -> BuiltScript.Ready(bytes, plan.target, state, plan.changedElsewhere)
    }
}
