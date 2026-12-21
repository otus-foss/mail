package com.otusfoss.mail.feature.folders.data

import com.otusfoss.core.jmap.JmapConnections
import com.otusfoss.core.jmap.JmapException
import com.otusfoss.core.jmap.login.JmapLogin
import com.otusfoss.mail.core.cache.MailCache
import com.otusfoss.mail.core.mail.MailFailure
import com.otusfoss.mail.core.mail.mailAccount
import com.otusfoss.mail.core.mailbox.Mailboxes
import com.otusfoss.mail.core.messages.data.EmailChangeQueue
import com.otusfoss.mail.feature.folders.domain.AccountFolderRules
import com.otusfoss.mail.feature.folders.domain.FolderRule
import com.otusfoss.mail.feature.folders.domain.FolderRuleRepository
import com.otusfoss.mail.feature.folders.domain.MailRule
import com.otusfoss.mail.feature.folders.domain.RuleAvailability
import com.otusfoss.mail.feature.folders.domain.RuleCheck
import com.otusfoss.mail.feature.folders.domain.RuleFailure
import com.otusfoss.mail.feature.folders.domain.RuleOutcome
import com.otusfoss.mail.feature.folders.domain.RuleSupport
import com.otusfoss.mail.feature.folders.domain.withFolderRules
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope

/**
 * Folder rules as a marked block in each account's active Sieve script, managed over JMAP
 * (RFC 9661). Otus changes only its block. A save uploads the new script as a blob, has the
 * server validate it, and then updates the script naming the state it was read in, so a change
 * made meanwhile on another device is refused instead of overwritten.
 */
class JmapFolderRuleRepository(
    private val connections: JmapConnections,
    mailboxes: Mailboxes,
    changes: EmailChangeQueue,
    cache: MailCache,
    /** The UTC offset, such as `+0200`, that day and time conditions are written in. */
    zone: () -> String = ::deviceZone,
) : FolderRuleRepository {
    private val existing = ExistingMail(connections, mailboxes, changes)
    private val kept = KeptFolderRules(cache)
    private val scripts = RuleScripts(mailboxes, zone)

    override suspend fun accounts(): List<AccountFolderRules> =
        coroutineScope { folderStorage { connections.savedLogins() }.map { async { load(it) } }.awaitAll() }

    private suspend fun load(login: JmapLogin): AccountFolderRules =
        kept.load(login.id) {
            try {
                val account = connections.mailAccount(login)
                when (val availability = ruleAvailability(account)) {
                    is RuleAvailability.Available -> {
                        scripts
                            .read(
                                account,
                                availability.support,
                            ).accountRules(account, availability)
                    }

                    else -> {
                        AccountFolderRules(login.id, login.name, availability)
                    }
                }
            } catch (error: JmapException) {
                AccountFolderRules(login.id, login.name, RuleAvailability.Failed(error.toRuleFailure()))
            }
        }

    override suspend fun save(
        account: AccountFolderRules,
        rules: Map<String, List<FolderRule>>,
        replaceEdits: Boolean,
    ): RuleOutcome = change(account, replaceEdits) { it.withFolderRules(rules) }

    override suspend fun keptRules(loginId: String): List<MailRule> = kept.rules(loginId)

    override suspend fun saveRules(
        account: AccountFolderRules,
        rules: List<MailRule>,
        replaceEdits: Boolean,
    ): RuleOutcome = change(account, replaceEdits) { rules }

    /** Reads the script again and saves the rules [edit] makes from its current rules. */
    private suspend fun change(
        account: AccountFolderRules,
        replaceEdits: Boolean,
        edit: (List<MailRule>) -> List<MailRule>,
    ): RuleOutcome {
        val support = account.support ?: return RuleOutcome.Failed(RuleFailure.Mail(MailFailure.NotPermitted))
        return try {
            folderStorage { connections.mailAccount(account.accountId) }
                ?.let { scripts.write(it, account, support, replaceEdits, edit) }
                ?: RuleOutcome.Failed(RuleFailure.NotFound)
        } catch (error: JmapException) {
            RuleOutcome.Failed(error.toRuleFailure())
        } catch (expected: UnwritableRuleText) {
            RuleOutcome.Failed(RuleFailure.UnwritableText)
        }
    }

    override suspend fun check(
        account: AccountFolderRules,
        rule: MailRule,
        others: List<MailRule>,
    ): RuleCheck {
        val support = account.support
        val missing = support?.let(rule::missingExtensions).orEmpty()
        return when {
            support == null -> RuleCheck.Unchecked
            missing.isNotEmpty() -> RuleCheck.Missing(missing)
            else -> checkOnServer(account.accountId, support, others + rule)
        }
    }

    private suspend fun checkOnServer(
        accountId: String,
        support: RuleSupport,
        rules: List<MailRule>,
    ): RuleCheck =
        try {
            folderStorage { connections.mailAccount(accountId) }
                ?.let { scripts.check(it, support, rules) }
                ?: RuleCheck.Unchecked
        } catch (_: JmapException) {
            RuleCheck.Unchecked
        } catch (expected: UnwritableRuleText) {
            RuleCheck.UnwritableText
        }

    override suspend fun existingCount(
        accountId: String,
        folderId: String,
        rule: FolderRule,
    ): Int? = existing.count(accountId, folderId, rule)

    override suspend fun moveExisting(
        accountId: String,
        folderId: String,
        rule: FolderRule,
    ): Int? = existing.move(accountId, folderId, rule)
}

/** The Sieve extensions this rule needs that the server does not list. Comparators are built in. */
private fun MailRule.missingExtensions(support: RuleSupport): List<String> =
    extensions(support).filterNot { it in support.extensions || it.startsWith("comparator-") }.sorted()
