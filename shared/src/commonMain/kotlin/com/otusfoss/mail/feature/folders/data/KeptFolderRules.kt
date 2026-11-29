package com.otusfoss.mail.feature.folders.data

import com.otusfoss.core.jmap.JmapJson
import com.otusfoss.mail.core.cache.CacheStorageException
import com.otusfoss.mail.core.cache.MailCache
import com.otusfoss.mail.core.cache.withAccount
import com.otusfoss.mail.core.mail.MailFailure
import com.otusfoss.mail.feature.folders.domain.AccountFolderRules
import com.otusfoss.mail.feature.folders.domain.MailRule
import com.otusfoss.mail.feature.folders.domain.RuleAvailability
import com.otusfoss.mail.feature.folders.domain.RuleFailure
import com.otusfoss.mail.feature.folders.domain.RuleScriptFacts
import com.otusfoss.mail.feature.folders.domain.RuleSupport
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException

/**
 * Keeps each login's rules, as the server last gave them, in [cache], so the folders show their
 * rules while the server cannot be reached. Only a server that does not answer brings the kept
 * rules back; any other answer, such as a server without rules, shows as it is. A save still needs
 * the server, which refuses one made from rules that changed since they were kept.
 */
internal class KeptFolderRules(
    private val cache: MailCache,
) {
    /**
     * Binds [loginId]'s cache before [fromServer] runs, so the rules of a login removed or
     * reconnected meanwhile are not kept.
     */
    suspend fun load(
        loginId: String,
        fromServer: suspend () -> AccountFolderRules,
    ): AccountFolderRules =
        cache.withAccount(loginId) { held ->
            val account = fromServer()
            when {
                account.availability is RuleAvailability.Available -> account.also { keep(held, it) }
                account.availability == UNREACHABLE -> kept(held, account) ?: account
                else -> account
            }
        }

    private suspend fun keep(
        held: MailCache,
        account: AccountFolderRules,
    ) {
        val support = account.support ?: return
        val script = account.script
        val text =
            JmapJson.encodeToString(
                Kept.serializer(),
                Kept(
                    support.extensions,
                    support.maxScriptBytes,
                    support.maxForwards,
                    blockJson(RuleBlock(account.rules.map { (id, rules) -> BlockFolder(id, "", rules) })),
                    StoredRules(account.mailRules.map { it.toStored() }).toJsonLine(),
                    script =
                        script?.run {
                            KeptScript(scriptId, scriptName, active, hasBlock, changedElsewhere, migrated, state)
                        },
                ),
            )
        try {
            if (held.value(account.accountId, RULES_VALUE) != text) {
                held.write(account.accountId) { putValue(RULES_VALUE, text) }
            }
        } catch (expected: CacheStorageException) {
            // The rules loaded; only their offline copy is missing.
        }
    }

    /** The rules kept for [loginId], without asking the server; empty when none are kept. */
    suspend fun rules(loginId: String): List<MailRule> =
        cache
            .withAccount(loginId) { held ->
                read(held, loginId)?.mailRules?.let(::parseRulesJson)?.rules?.mapNotNull {
                    it.rule
                }
            }.orEmpty()

    private suspend fun read(
        held: MailCache,
        loginId: String,
    ): Kept? =
        try {
            held.value(loginId, RULES_VALUE)?.let { JmapJson.decodeFromString(Kept.serializer(), it) }
        } catch (expected: CacheStorageException) {
            null
        } catch (expected: SerializationException) {
            null
        }

    private suspend fun kept(
        held: MailCache,
        account: AccountFolderRules,
    ): AccountFolderRules? {
        val kept = read(held, account.accountId)
        val block = kept?.let { parseBlockJson(it.rules) }
        return block?.let {
            account.copy(
                availability =
                    RuleAvailability.Available(
                        RuleSupport(kept.extensions, kept.maxScriptBytes, kept.maxForwards),
                    ),
                rules = block.folders.associate { it.id to it.rules },
                mailRules =
                    kept.mailRules
                        ?.let(::parseRulesJson)
                        ?.rules
                        ?.mapNotNull { it.rule }
                        .orEmpty(),
                script =
                    kept.script?.run {
                        RuleScriptFacts(scriptId, scriptName, active, hasBlock, changedElsewhere, migrated, state)
                    },
            )
        }
    }

    private companion object {
        val UNREACHABLE = RuleAvailability.Failed(RuleFailure.Mail(MailFailure.Unreachable))
        const val RULES_VALUE = "folder-rules"
    }
}

/** What the device keeps of one login's rules: what its server can run, the rules, and their script. */
@Serializable
private class Kept(
    val extensions: Set<String>,
    val maxScriptBytes: Long? = null,
    val maxForwards: Int? = null,
    /** The rules by folder, as the JSON line of the script's block holds them. */
    val rules: String,
    /** Every v3 rule, as the block's `otus-rules-v3` line holds them; null in copies kept before v3. */
    val mailRules: String? = null,
    val script: KeptScript? = null,
)

@Serializable
private class KeptScript(
    val scriptId: String?,
    val scriptName: String,
    val active: Boolean,
    val hasBlock: Boolean,
    val changedElsewhere: Boolean,
    val migrated: Boolean,
    val state: String,
)
