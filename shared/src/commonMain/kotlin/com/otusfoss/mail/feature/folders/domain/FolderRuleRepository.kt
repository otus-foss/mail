package com.otusfoss.mail.feature.folders.domain

import com.otusfoss.mail.core.mail.MailFailure

/** What the account's server can run, from its advertised Sieve extensions (RFC 9661, section 1.3). */
data class RuleSupport(
    val extensions: Set<String>,
    /** The largest script the server stores, in octets; null when unlimited. */
    val maxScriptBytes: Long? = null,
    /**
     * How many times one mail may be forwarded (RFC 9661, `maxNumberRedirects`); null when
     * unlimited. Stalwart skips any forward past it without an error.
     */
    val maxForwards: Int? = null,
) {
    /** Filing by folder id (RFC 9042) keeps rules working after a folder is renamed or moved. */
    val filesById: Boolean
        get() = MAILBOX_ID in extensions

    /** Running another script with `include` (RFC 6609), which keeps Stalwart's `managed` script on. */
    val canInclude: Boolean
        get() = "include" in extensions

    val canMatchBody: Boolean
        get() = "body" in extensions

    /** Arrival day and time (RFC 5260); a time range compares with `:value` (RFC 5231). */
    val canMatchTime: Boolean
        get() = "date" in extensions && RELATIONAL in extensions

    val canMatchSpam: Boolean
        get() = ("spamtest" in extensions || "spamtestplus" in extensions) && RELATIONAL in extensions

    fun supports(rule: FolderRule): Boolean = rule.conditions.all(::supports)

    fun supports(condition: RuleCondition): Boolean =
        when (condition) {
            is RuleCondition.Text -> condition.field != TextField.Body || canMatchBody
            is RuleCondition.When -> canMatchTime
            is RuleCondition.Spam -> canMatchSpam
            else -> true
        }

    private companion object {
        const val MAILBOX_ID = "mailboxid"
        const val RELATIONAL = "relational"
    }
}

/** Whether an account's server can run rules, and why not. */
sealed interface RuleAvailability {
    data class Available(
        val support: RuleSupport,
    ) : RuleAvailability

    /** No `urn:ietf:params:jmap:sieve`, or no `fileinto`: the folder page hides its Rules row. */
    data object RulesUnavailable : RuleAvailability

    data class Failed(
        val reason: RuleFailure,
    ) : RuleAvailability
}

/**
 * The Sieve script that holds the Otus block. [scriptId] is null when the account has no script yet
 * and saving creates "Otus Mail". [state] is the `SieveScript` state the rules were read in; a save
 * names it in `ifInState`, so a change made meanwhile elsewhere is refused instead of overwritten.
 */
data class RuleScriptFacts(
    val scriptId: String?,
    val scriptName: String,
    /** The server runs this script now. Saving activates it otherwise. */
    val active: Boolean,
    val hasBlock: Boolean,
    /** The block was edited in another app; saving replaces those edits, so the UI asks first. */
    val changedElsewhere: Boolean,
    /**
     * The rules came from the old "Otus Mail" script (`# otus-rules-v1`); the next save writes
     * them into the block.
     */
    val migrated: Boolean,
    val state: String,
)

/** One account's folder rules: for each folder id, its rules in folder order. */
data class AccountFolderRules(
    val accountId: String,
    val accountName: String,
    val availability: RuleAvailability,
    val rules: Map<String, List<FolderRule>> = emptyMap(),
    val script: RuleScriptFacts? = null,
    /** Every v3 rule of the account, in order; [rules] shows the folder page's part of them. */
    val mailRules: List<MailRule> = emptyList(),
) {
    val support: RuleSupport?
        get() = (availability as? RuleAvailability.Available)?.support

    val changedElsewhere: Boolean
        get() = script?.changedElsewhere == true

    fun rulesFor(folderId: String): List<FolderRule> = rules[folderId].orEmpty()
}

sealed interface RuleFailure {
    /** Another device or app changed the script first. */
    data object ChangedElsewhere : RuleFailure

    /** The server's validation refused the script; the outcome carries its explanation. */
    data object Invalid : RuleFailure

    data object TooLarge : RuleFailure

    /** A rule or the name of a folder it files into holds `${`, which the server would expand; see [isRuleText]. */
    data object UnwritableText : RuleFailure

    data object TooMany : RuleFailure

    data object NotFound : RuleFailure

    /**
     * Stalwart's vacation reply is the active script, and the server cannot run it from the
     * rules' script with `include`. It is reserved and cannot be edited over JMAP, so rules need
     * the vacation reply turned off first.
     */
    data object VacationActive : RuleFailure

    /**
     * A newer Otus Mail saved the rules in a format this version cannot read. Saving would drop
     * them, so this version only says to update.
     */
    data object NewerVersion : RuleFailure

    /** The server lacks an extension a rule needs, or a pattern cannot be written for it. */
    data object Unwritable : RuleFailure

    data class Mail(
        val failure: MailFailure,
    ) : RuleFailure
}

/** What the server says about a rule before it is saved. */
sealed interface RuleCheck {
    /** The server accepts the script with the rule in it. */
    data object Fine : RuleCheck

    /** The Sieve extensions the rule needs that the server does not list, such as `body`. */
    data class Missing(
        val extensions: List<String>,
    ) : RuleCheck

    /** The server's validation refused the script; [detail] is its explanation, if it gave one. */
    data class Refused(
        val detail: String?,
    ) : RuleCheck

    /** This rule, another one, or a folder's name holds text the server would expand; see [isRuleText]. */
    data object UnwritableText : RuleCheck

    /** The server could not be asked, such as while offline; saving checks again. */
    data object Unchecked : RuleCheck
}

sealed interface RuleOutcome {
    data object Saved : RuleOutcome

    /**
     * The block was edited in another app, or holds rules this version cannot read, and the save
     * did not say to replace it. Nothing was saved; only the user can choose to replace those edits.
     */
    data object EditedElsewhere : RuleOutcome

    /** [detail] is the server's explanation, such as a Sieve syntax error. */
    data class Failed(
        val reason: RuleFailure,
        val detail: String? = null,
    ) : RuleOutcome
}

/**
 * Rules live in a marked block of each account's active Sieve script, so they run on the server
 * while the app is closed. Any call can throw [FolderStorageException] when saved accounts cannot
 * be read.
 */
interface FolderRuleRepository {
    suspend fun accounts(): List<AccountFolderRules>

    /**
     * The rules kept on this device for the login [loginId], as the last load saw them, without
     * asking the server. The new-mail check runs the phone rules from these.
     */
    suspend fun keptRules(loginId: String): List<MailRule> = emptyList()

    /** Saves every v3 rule of [account] at once, as the Rules page edits them, under the same guards as [save]. */
    suspend fun saveRules(
        account: AccountFolderRules,
        rules: List<MailRule>,
        replaceEdits: Boolean = false,
    ): RuleOutcome

    /**
     * Whether [account]'s server would run [rule] next to [others], without saving: first the
     * extensions it lists, then its validation of the whole script.
     */
    suspend fun check(
        account: AccountFolderRules,
        rule: MailRule,
        others: List<MailRule>,
    ): RuleCheck = RuleCheck.Unchecked

    /**
     * Replaces every folder's own rules with [rules], keyed by folder id: a folder missing from it
     * loses its rules, and rules of other kinds stay. A block
     * that changed elsewhere ([RuleScriptFacts.changedElsewhere], checked on a fresh read) is kept
     * and the outcome is [RuleOutcome.EditedElsewhere], unless [replaceEdits] says the user chose
     * to replace it. Rules holding text the server would expand are refused with
     * [RuleFailure.UnwritableText].
     */
    suspend fun save(
        account: AccountFolderRules,
        rules: Map<String, List<FolderRule>>,
        replaceEdits: Boolean = false,
    ): RuleOutcome

    /**
     * How many messages in the Inbox and Archive [rule] matches, for "Move the N that are already
     * here"; null when JMAP cannot filter by its conditions or the server cannot be read.
     */
    suspend fun existingCount(
        accountId: String,
        folderId: String,
        rule: FolderRule,
    ): Int?

    /** Moves the Inbox and Archive mail [rule] matches into [folderId]; how many moved, or null on failure. */
    suspend fun moveExisting(
        accountId: String,
        folderId: String,
        rule: FolderRule,
    ): Int?
}

/** [rule] added as the folder's last rule. */
fun Map<String, List<FolderRule>>.withAdded(
    folderId: String,
    rule: FolderRule,
): Map<String, List<FolderRule>> = this + (folderId to get(folderId).orEmpty() + rule)

/** The folder's rule at [index] replaced with [rule]; unchanged when there is none. */
fun Map<String, List<FolderRule>>.withReplaced(
    folderId: String,
    index: Int,
    rule: FolderRule,
): Map<String, List<FolderRule>> =
    this + (folderId to get(folderId).orEmpty().mapIndexed { at, old -> if (at == index) rule else old })

/** The folder without its rule at [index]; a folder left without rules drops out. */
fun Map<String, List<FolderRule>>.withRemoved(
    folderId: String,
    index: Int,
): Map<String, List<FolderRule>> {
    val left = get(folderId).orEmpty().filterIndexed { at, _ -> at != index }
    return if (left.isEmpty()) this - folderId else this + (folderId to left)
}
