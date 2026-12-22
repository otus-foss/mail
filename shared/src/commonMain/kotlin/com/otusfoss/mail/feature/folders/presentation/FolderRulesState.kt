package com.otusfoss.mail.feature.folders.presentation

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.otusfoss.mail.core.mailbox.MailFolder
import com.otusfoss.mail.feature.folders.domain.AccountFolderRules
import com.otusfoss.mail.feature.folders.domain.FolderRule
import com.otusfoss.mail.feature.folders.domain.FolderRuleRepository
import com.otusfoss.mail.feature.folders.domain.FolderStorageException
import com.otusfoss.mail.feature.folders.domain.MailRule
import com.otusfoss.mail.feature.folders.domain.RuleAvailability
import com.otusfoss.mail.feature.folders.domain.RuleCheck
import com.otusfoss.mail.feature.folders.domain.RuleFailure
import com.otusfoss.mail.feature.folders.domain.RuleOutcome
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/**
 * Each account's folder rules. Every change rewrites the account's whole Otus block from the
 * loaded rules, and stays busy until the reload after it ends, so the next change builds on the
 * saved rules and their state. A refused save keeps the server's script and says why in [notice].
 * It belongs to the process, so a save finishes and can be undone after the activity is recreated.
 */
class FolderRulesState(
    private val repository: FolderRuleRepository,
    private val scope: CoroutineScope,
) {
    var accounts by mutableStateOf(emptyList<AccountFolderRules>())
        private set
    var loading by mutableStateOf(false)
        private set
    var busy by mutableStateOf(false)
        private set

    /** Why the last change or load failed, worded for the user, such as the server's validation error. */
    var notice by mutableStateOf<String?>(null)
        private set

    /** A change waiting for the user to replace rules edited in another app; see [submit]. */
    var replaceRequest by mutableStateOf<ReplaceRequest?>(null)
        private set
    private val loads = LatestLoad(scope)
    private var saving: Job? = null

    fun refresh() {
        loads.start(::load)
    }

    /** How many Inbox and Archive messages [rule] matches; null hides "Move the N that are already here". */
    suspend fun existingCount(
        accountId: String,
        folderId: String,
        rule: FolderRule,
    ): Int? =
        try {
            repository.existingCount(accountId, folderId, rule)
        } catch (expected: FolderStorageException) {
            null
        }

    /** Moves the Inbox and Archive mail [rule] matches into [folderId]; [onMoved] gets how many, or null on failure. */
    fun moveExisting(
        accountId: String,
        folderId: String,
        rule: FolderRule,
        onMoved: (Int?) -> Unit = {},
    ) {
        scope.launch {
            val moved =
                try {
                    repository.moveExisting(accountId, folderId, rule)
                } catch (expected: FolderStorageException) {
                    null
                }
            if (moved == null) notice = MOVE_FAILED_NOTICE
            onMoved(moved)
        }
    }

    /**
     * Saves the rules [build] makes from [accountId]'s loaded rules; [onSaved] runs only when it
     * worked. When the block was edited in another app, the change waits in [replaceRequest] unless
     * [replacing] says the user already chose to replace those edits. A caller off the folder page
     * passes [onFailed]: it gets the reason whenever the change is not saved, and a change to rules
     * edited elsewhere is not saved, because only the folder page asks.
     */
    fun submit(
        accountId: String,
        onSaved: suspend () -> Unit = {},
        replacing: Boolean = false,
        onFailed: ((String) -> Unit)? = null,
        build: (Map<String, List<FolderRule>>) -> Map<String, List<FolderRule>>,
    ) = change(
        RuleChange(
            accountId,
            onSaved,
            onFailed = { reason -> if (reason != null) onFailed?.invoke(reason) },
            asks = onFailed == null,
        ) { account, replaceEdits -> repository.save(account, build(account.rules), replaceEdits) },
        replacing,
    )

    /** Whether [accountId]'s server would run [rule] next to [others]; see [FolderRuleRepository.check]. */
    suspend fun check(
        accountId: String,
        rule: MailRule,
        others: List<MailRule>,
    ): RuleCheck = account(accountId)?.let { repository.check(it, rule, others) } ?: RuleCheck.Unchecked

    /**
     * Saves the whole rule list [build] makes from [accountId]'s rules, as the Rules page edits it,
     * after any save still running. [onFailed] gets why it was not saved, or null when the user kept
     * edits made in another app; without [asks], those refuse the change instead of asking.
     */
    fun submitRules(
        accountId: String,
        onSaved: suspend () -> Unit = {},
        onFailed: (String?) -> Unit = {},
        asks: Boolean = true,
        build: (List<MailRule>) -> List<MailRule>,
    ) {
        val change =
            RuleChange(accountId, onSaved, onFailed, asks) { account, replaceEdits ->
                val next = build(account.mailRules).sortedBy { it.order }
                val outcome = repository.saveRules(account, next, replaceEdits)
                // The list shows the change before the reload, so a toast about it never comes first.
                if (outcome == RuleOutcome.Saved) {
                    accounts = accounts.map { if (it.accountId == accountId) it.copy(mailRules = next) else it }
                }
                outcome
            }
        scope.launch {
            while (busy) saving?.join()
            change(change)
        }
    }

    private fun change(
        change: RuleChange,
        replacing: Boolean = false,
    ) {
        val account = account(change.accountId)
        val refusal =
            when {
                busy -> BUSY_NOTICE
                account?.support == null -> account.unavailable().message()
                account.changedElsewhere && !replacing && !change.asks -> EDITED_ELSEWHERE_NOTICE
                else -> null
            }
        if (refusal != null || account == null) {
            if (change.asks) notice = refusal
            change.onFailed(refusal)
        } else if (account.changedElsewhere && !replacing) {
            replaceRequest =
                ReplaceRequest(
                    replace = {
                        replaceRequest = null
                        change(change, replacing = true)
                    },
                    keep = { change.onFailed(null) },
                )
        } else {
            replaceRequest = null
            saving = save(account, change, replacing)
        }
    }

    /** Leaves the edits made in another app as they are, so the waiting change is not saved. */
    fun dismissReplace() {
        replaceRequest?.keep?.invoke()
        replaceRequest = null
    }

    private fun save(
        account: AccountFolderRules,
        change: RuleChange,
        replacing: Boolean,
    ): Job {
        busy = true
        notice = null
        return scope.launch {
            try {
                val outcome = change.write(account, replacing)
                val refusal =
                    when (outcome) {
                        RuleOutcome.Saved -> null
                        RuleOutcome.EditedElsewhere -> EDITED_ELSEWHERE_NOTICE
                        is RuleOutcome.Failed -> outcome.reason.message(outcome.detail)
                    }
                if (refusal == null) {
                    change.onSaved()
                } else {
                    notice = refusal
                    change.onFailed(refusal)
                }
                refresh()
                loads.awaitLatest()
            } catch (expected: FolderStorageException) {
                notice = STORAGE_NOTICE
                change.onFailed(STORAGE_NOTICE)
            } finally {
                busy = false
            }
        }
    }

    private suspend fun load(isLatest: () -> Boolean) {
        loading = true
        try {
            val loaded = repository.accounts()
            if (isLatest()) accounts = loaded
        } catch (expected: FolderStorageException) {
            if (isLatest()) notice = STORAGE_NOTICE
        } finally {
            // A replaced load can finish after the newer one started; only the newest ends loading.
            if (isLatest()) loading = false
        }
    }
}

fun FolderRulesState.account(accountId: String): AccountFolderRules? =
    accounts.firstOrNull {
        it.accountId == accountId
    }

/** The folder's rules in order; empty while they load or when the server has none. */
fun FolderRulesState.rules(folder: MailFolder): List<FolderRule> =
    account(folder.accountId)?.rulesFor(folder.id).orEmpty()

/** Asks before a change replaces rules edited in another app: [replace] saves it anyway, [keep] gives it up. */
class ReplaceRequest(
    val replace: () -> Unit,
    val keep: () -> Unit,
)

/** One change to an account's rules, which [write] saves. */
private class RuleChange(
    val accountId: String,
    val onSaved: suspend () -> Unit,
    val onFailed: (String?) -> Unit,
    /** Whether the page asks before it replaces rules edited in another app, and shows a refusal itself. */
    val asks: Boolean,
    val write: suspend (AccountFolderRules, replaceEdits: Boolean) -> RuleOutcome,
)

private const val BUSY_NOTICE = "Rules are still saving. Try again."
private const val EDITED_ELSEWHERE_NOTICE =
    "These rules were edited in another app. Change them on the folder's page first."
private const val MOVE_FAILED_NOTICE = "The rule is saved, but moving the mail already here failed. Try again."

/** Why this account's rules cannot change: the reason they failed to load, or that it is gone. */
private fun AccountFolderRules?.unavailable(): RuleFailure =
    (this?.availability as? RuleAvailability.Failed)?.reason ?: RuleFailure.NotFound
