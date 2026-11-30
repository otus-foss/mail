package com.otusfoss.mail.feature.folders.data

import com.otusfoss.core.jmap.GetMethod
import com.otusfoss.core.jmap.JmapCapability
import com.otusfoss.core.jmap.JmapConnections
import com.otusfoss.core.jmap.JmapException
import com.otusfoss.core.jmap.SetError
import com.otusfoss.core.jmap.login.JmapLogin
import com.otusfoss.core.jmap.login.LoginStore
import com.otusfoss.mail.core.cache.MailCache
import com.otusfoss.mail.core.mail.MailAccount
import com.otusfoss.mail.core.mail.MailFailure
import com.otusfoss.mail.core.mail.mailAccount
import com.otusfoss.mail.core.mailbox.MailFolder
import com.otusfoss.mail.core.mailbox.MailboxRole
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
import com.otusfoss.mail.feature.folders.domain.RulePhase
import com.otusfoss.mail.feature.folders.domain.RuleScriptFacts
import com.otusfoss.mail.feature.folders.domain.RuleSupport
import com.otusfoss.mail.feature.folders.domain.folderRules
import com.otusfoss.mail.feature.folders.domain.withFolderRules
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.datetime.TimeZone
import kotlinx.datetime.offsetAt
import kotlin.time.Clock

/**
 * Folder rules as a marked block in each account's active Sieve script, managed over JMAP
 * (RFC 9661). Otus changes only its block. A save uploads the new script as a blob, has the
 * server validate it, and then updates the script naming the state it was read in, so a change
 * made meanwhile on another device is refused instead of overwritten.
 */
class JmapFolderRuleRepository(
    private val connections: JmapConnections,
    private val mailboxes: Mailboxes,
    changes: EmailChangeQueue,
    cache: MailCache,
    /** The UTC offset, such as `+0200`, that day and time conditions are written in. */
    private val zone: () -> String = ::deviceZone,
) : FolderRuleRepository {
    private val existing = ExistingMail(connections, mailboxes, changes)
    private val kept = KeptFolderRules(cache)

    override suspend fun accounts(): List<AccountFolderRules> =
        coroutineScope { folderStorage { connections.savedLogins() }.map { async { load(it) } }.awaitAll() }

    private suspend fun load(login: JmapLogin): AccountFolderRules =
        kept.load(login.id) {
            try {
                val account = connections.mailAccount(login)
                when (val availability = availability(account)) {
                    is RuleAvailability.Available -> loadRules(account, availability)
                    else -> AccountFolderRules(login.id, login.name, availability)
                }
            } catch (error: JmapException) {
                AccountFolderRules(login.id, login.name, RuleAvailability.Failed(error.toRuleFailure()))
            }
        }

    private suspend fun loadRules(
        account: MailAccount,
        availability: RuleAvailability.Available,
    ): AccountFolderRules {
        val read = read(account, availability.support)
        val plan =
            read.plan?.takeUnless { it.newer }
                ?: return AccountFolderRules(
                    account.login.id,
                    account.login.name,
                    RuleAvailability.Failed(read.plan?.let { RuleFailure.NewerVersion } ?: RuleFailure.VacationActive),
                )
        return AccountFolderRules(
            accountId = account.login.id,
            accountName = account.login.name,
            availability = availability,
            rules = plan.mailRules(read.folders).folderRules(),
            mailRules = plan.mailRules(read.folders),
            script =
                RuleScriptFacts(
                    scriptId = plan.target?.id,
                    scriptName = plan.target?.name ?: RULES_SCRIPT,
                    active = plan.target?.isActive == true,
                    hasBlock = plan.hasBlock,
                    changedElsewhere = plan.changedElsewhere,
                    migrated = plan.migrated,
                    state = read.state,
                ),
        )
    }

    override suspend fun save(
        account: AccountFolderRules,
        rules: Map<String, List<FolderRule>>,
    ): RuleOutcome = change(account) { it.withFolderRules(rules) }

    override suspend fun keptRules(loginId: String): List<MailRule> = kept.rules(loginId)

    override suspend fun saveRules(
        account: AccountFolderRules,
        rules: List<MailRule>,
    ): RuleOutcome = change(account) { rules }

    /** Reads the script again and saves the rules [edit] makes from its current rules. */
    private suspend fun change(
        account: AccountFolderRules,
        edit: (List<MailRule>) -> List<MailRule>,
    ): RuleOutcome {
        val support = account.support ?: return RuleOutcome.Failed(RuleFailure.Mail(MailFailure.NotPermitted))
        return try {
            folderStorage { connections.mailAccount(account.accountId) }
                ?.let { write(it, support, account.script?.state, edit) }
                ?: RuleOutcome.Failed(RuleFailure.NotFound)
        } catch (error: JmapException) {
            RuleOutcome.Failed(error.toRuleFailure())
        }
    }

    private suspend fun write(
        account: MailAccount,
        support: RuleSupport,
        state: String?,
        edit: (List<MailRule>) -> List<MailRule>,
    ): RuleOutcome {
        val script =
            when (val built = build(account, support, edit)) {
                is Built.Script -> built
                is Built.Refused -> return RuleOutcome.Failed(built.reason)
            }
        return when {
            state != null && script.state != state -> RuleOutcome.Failed(RuleFailure.ChangedElsewhere)
            else -> store(account, script)
        }
    }

    override suspend fun check(
        account: AccountFolderRules,
        rule: MailRule,
        others: List<MailRule>,
    ): RuleCheck {
        val support = account.support ?: return RuleCheck.Unchecked
        val missing = rule.extensions(support).filterNot { it in support.extensions || it.startsWith("comparator-") }
        if (missing.isNotEmpty()) return RuleCheck.Missing(missing.sorted())
        return try {
            val mail = folderStorage { connections.mailAccount(account.accountId) } ?: return RuleCheck.Unchecked
            when (val built = build(mail, support) { others + rule }) {
                is Built.Refused -> {
                    RuleCheck.Unchecked
                }

                is Built.Script -> {
                    validate(mail, built.bytes)?.let { RuleCheck.Refused(it.description) }
                        ?: RuleCheck.Fine
                }
            }
        } catch (_: JmapException) {
            RuleCheck.Unchecked
        }
    }

    /** The script with the rules [edit] makes from the stored ones, or why it cannot be written. */
    private suspend fun build(
        account: MailAccount,
        support: RuleSupport,
        edit: (List<MailRule>) -> List<MailRule>,
    ): Built {
        val read = read(account, support)
        val plan = read.plan ?: return Built.Refused(RuleFailure.VacationActive)
        val current = plan.storedRules(read.folders)
        if (plan.newer || current.readOnly || current.rules.any { it.rule == null && it.phase != RulePhase.Phone }) {
            return Built.Refused(RuleFailure.NewerVersion)
        }
        val next = current.edited(edit(current.rules.mapNotNull { it.rule }), today())
        val junk = read.folders.firstOrNull { it.role == MailboxRole.Junk }?.id
        val sieve =
            plan.withManaged(
                arrivalSieve(
                    next.rules.mapNotNull { it.rule },
                    ArrivalTarget(mailboxPaths(read.folders), junk),
                    support,
                    zone(),
                ),
            )
        val block = encodeRulesBlock(next.copy(zone = zone()), sieve.lines)
        val bytes = plan.withBlock(block, requireLine(sieve.extensions)).encodeToByteArray()
        return when {
            sieve.unwritable.isNotEmpty() -> Built.Refused(RuleFailure.Unwritable)
            support.maxScriptBytes?.let { bytes.size > it } == true -> Built.Refused(RuleFailure.TooLarge)
            else -> Built.Script(bytes, plan.target, read.state)
        }
    }

    /** Validates [script] first, so a script the server refuses never replaces the one that runs. */
    private suspend fun store(
        account: MailAccount,
        script: Built.Script,
    ): RuleOutcome {
        val blob = account.connection.upload(account.id, script.bytes, SIEVE_MEDIA_TYPE)
        val refusal = account.connection.call(SieveValidateMethod(account.id, blob.blobId))
        val error =
            refusal ?: account.connection
                .call(scriptSet(account.id, script.target, blob.blobId, script.state))
                .firstError
        return when {
            refusal != null -> RuleOutcome.Failed(RuleFailure.Invalid, refusal.description)
            error != null -> RuleOutcome.Failed(error.toRuleFailure(), error.description)
            else -> RuleOutcome.Saved
        }
    }

    /** Uploads [bytes] and has the server check them without storing a script; its refusal, or null. */
    private suspend fun validate(
        account: MailAccount,
        bytes: ByteArray,
    ): SetError? {
        val blob = account.connection.upload(account.id, bytes, SIEVE_MEDIA_TYPE)
        return account.connection.call(SieveValidateMethod(account.id, blob.blobId))
    }

    /** The scripts and their state, the folders, and the plan, which reads script text as needed. */
    private suspend fun read(
        account: MailAccount,
        support: RuleSupport,
    ): ScriptRead {
        val scripts = account.connection.call(GetMethod(SieveScriptType, account.id, properties = SCRIPT_PROPERTIES))
        // Fresh folders, so a rule for a folder made on another device keeps its path.
        val folders = mailboxes.sync(account)
        val plan = planScript(scripts.list, support) { download(account, it, support) }
        return ScriptRead(scripts.state, folders, plan)
    }

    private suspend fun download(
        account: MailAccount,
        script: SieveScriptObject,
        support: RuleSupport,
    ): String {
        val limit = (support.maxScriptBytes ?: MAX_SCRIPT_BYTES).coerceIn(1, MAX_SCRIPT_BYTES)
        return account.connection
            .download(account.id, script.blobId, SIEVE_MEDIA_TYPE, limit)
            .bytes
            .decodeToString()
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

    /** A script ready to store, read in [state], or why it cannot be written. */
    private sealed interface Built {
        class Script(
            val bytes: ByteArray,
            val target: SieveScriptObject?,
            val state: String,
        ) : Built

        class Refused(
            val reason: RuleFailure,
        ) : Built
    }

    private class ScriptRead(
        val state: String,
        val folders: List<MailFolder>,
        val plan: ScriptPlan?,
    )

    private companion object {
        const val MAX_SCRIPT_BYTES = 1024L * 1024
        val SCRIPT_PROPERTIES = listOf("id", "name", "blobId", "isActive")
    }
}

/** Rules need Sieve with `fileinto`; other extensions only unlock more conditions and filing by id. */
private fun availability(account: MailAccount): RuleAvailability {
    val capability =
        account.capability(JmapCapability.SIEVE, SieveCapability.serializer())
            ?: return RuleAvailability.RulesUnavailable
    val support =
        RuleSupport(
            capability.sieveExtensions.toSet(),
            capability.maxSizeScript,
            capability.maxNumberRedirects?.coerceIn(0, Int.MAX_VALUE.toLong())?.toInt(),
        )
    return if ("fileinto" in support.extensions) {
        RuleAvailability.Available(support)
    } else {
        RuleAvailability.RulesUnavailable
    }
}

/** The device's current UTC offset as Sieve's `:zone` takes it (RFC 5260, section 4.1), such as `+0200`. */
internal fun deviceZone(): String {
    val seconds =
        TimeZone
            .currentSystemDefault()
            .offsetAt(Clock.System.now())
            .totalSeconds
    val minutes = kotlin.math.abs(seconds) / SECONDS_PER_MINUTE
    val sign = if (seconds < 0) "-" else "+"
    val hours = (minutes / MINUTES_PER_HOUR).toString().padStart(2, '0')
    return sign + hours + (minutes % MINUTES_PER_HOUR).toString().padStart(2, '0')
}

private const val SECONDS_PER_MINUTE = 60
private const val MINUTES_PER_HOUR = 60
