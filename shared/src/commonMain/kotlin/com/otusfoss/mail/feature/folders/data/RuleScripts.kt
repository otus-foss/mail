package com.otusfoss.mail.feature.folders.data

import com.otusfoss.core.jmap.GetMethod
import com.otusfoss.core.jmap.GetResult
import com.otusfoss.core.jmap.SetError
import com.otusfoss.mail.core.mail.MailAccount
import com.otusfoss.mail.core.mailbox.Mailboxes
import com.otusfoss.mail.feature.folders.domain.AccountFolderRules
import com.otusfoss.mail.feature.folders.domain.MailRule
import com.otusfoss.mail.feature.folders.domain.RuleCheck
import com.otusfoss.mail.feature.folders.domain.RuleFailure
import com.otusfoss.mail.feature.folders.domain.RuleOutcome
import com.otusfoss.mail.feature.folders.domain.RuleSupport

/** Reads, builds, and stores the script that holds an account's Otus block. */
internal class RuleScripts(
    private val mailboxes: Mailboxes,
    /** The UTC offset, such as `+0200`, that day and time conditions are written in. */
    private val zone: () -> String,
) {
    /** The account's scripts without their text. */
    suspend fun list(account: MailAccount): GetResult<SieveScriptObject> =
        account.connection.call(GetMethod(SieveScriptType, account.id, properties = SCRIPT_PROPERTIES))

    /** The scripts and their state, the folders, and the plan, which reads script text as needed. */
    suspend fun read(
        account: MailAccount,
        support: RuleSupport,
    ): ScriptRead {
        val scripts = list(account)
        // Fresh folders, so a rule for a folder made on another device keeps its path.
        val folders = mailboxes.sync(account)
        val plan = planScript(scripts.list, support) { download(account, it, support) }
        return ScriptRead(scripts.state, folders, plan)
    }

    /**
     * Makes the rules in the script [scriptId] run together with `managed`, writing the script only
     * when it does not include `managed` yet. Returns the id of the script that runs them, which a
     * converted old script can change, or null when they cannot be written.
     */
    suspend fun runWithManaged(
        account: MailAccount,
        support: RuleSupport,
        scriptId: String,
    ): String? {
        val scripts = list(account)
        // Another app started a script of its own, which stays.
        if (!support.runsBesideReply(scripts.list) || scripts.list.runsOther(scriptId)) return null
        // Planned as if the script ran, also when the server just stopped it.
        val running = scripts.list.map { it.copy(isActive = it.id == scriptId) }
        val planned = planScript(running, support) { download(account, it, support) }
        // The server's own copy, whose `isActive` says whether storing it must also start it.
        val target = scripts.list.firstOrNull { it.id == planned?.target?.id }
        val runs =
            when {
                planned == null || target == null -> false
                planned.includedManaged -> target.isActive || activate(account, target.id, replacing = scriptId)
                else -> storeWithManaged(account, support, scripts.state, planned.copy(target = target))
            }
        return target?.id.takeIf { runs }
    }

    private suspend fun storeWithManaged(
        account: MailAccount,
        support: RuleSupport,
        state: String,
        plan: ScriptPlan,
    ): Boolean {
        val read = ScriptRead(state, mailboxes.sync(account), plan.copy(includesManaged = true))
        val built = read.build(support) { it }
        return built is BuiltScript.Ready && !built.editedElsewhere && store(account, built) == RuleOutcome.Saved
    }

    /**
     * Has the server run the stored script [scriptId] in place of the one that runs now, unless that
     * is a script with rules other than [replacing], which another app has started meanwhile.
     */
    suspend fun activate(
        account: MailAccount,
        scriptId: String,
        replacing: String = scriptId,
    ): Boolean {
        val scripts = list(account)
        if (scripts.list.runsOther(replacing)) return false
        return account.connection.call(scriptActivation(account.id, scriptId, scripts.state)).firstError == null
    }

    /** Saves the rules [edit] makes from the current ones, read again so no caller can skip the guards. */
    suspend fun write(
        account: MailAccount,
        loaded: AccountFolderRules,
        support: RuleSupport,
        replaceEdits: Boolean,
        edit: (List<MailRule>) -> List<MailRule>,
    ): RuleOutcome {
        val state = loaded.script?.state
        return when (val built = read(account, support).build(support, edit)) {
            is BuiltScript.Refused -> {
                RuleOutcome.Failed(built.reason)
            }

            is BuiltScript.Ready -> {
                when {
                    state != null && built.state != state -> RuleOutcome.Failed(RuleFailure.ChangedElsewhere)
                    built.editedElsewhere && !replaceEdits -> RuleOutcome.EditedElsewhere
                    else -> store(account, built)
                }
            }
        }
    }

    /** Whether the server would run [rules], without storing them. */
    suspend fun check(
        account: MailAccount,
        support: RuleSupport,
        rules: List<MailRule>,
    ): RuleCheck =
        when (val built = read(account, support).build(support) { rules }) {
            is BuiltScript.Refused -> {
                RuleCheck.Unchecked
            }

            is BuiltScript.Ready -> {
                upload(account, built.bytes).refusal?.let { RuleCheck.Refused(it.description) } ?: RuleCheck.Fine
            }
        }

    /** The script with the rules [edit] makes from the stored ones, or why it cannot be written. */
    private fun ScriptRead.build(
        support: RuleSupport,
        edit: (List<MailRule>) -> List<MailRule>,
    ): BuiltScript {
        val current = plan?.storedRules(folders)
        return when {
            plan == null || current == null -> {
                BuiltScript.Refused(RuleFailure.VacationActive)
            }

            plan.newer || current.unreadable -> {
                BuiltScript.Refused(RuleFailure.NewerVersion)
            }

            else -> {
                val next = current.edited(edit(current.rules.mapNotNull { it.rule }), today())
                scriptWith(plan, next, support, zone())
            }
        }
    }

    /** Validates [script] first, so a script the server refuses never replaces the one that runs. */
    private suspend fun store(
        account: MailAccount,
        script: BuiltScript.Ready,
    ): RuleOutcome {
        val uploaded = upload(account, script.bytes)
        val error =
            uploaded.refusal ?: account.connection
                .call(scriptSet(account.id, script.target, uploaded.blobId, script.state))
                .firstError
        return when {
            uploaded.refusal != null -> RuleOutcome.Failed(RuleFailure.Invalid, uploaded.refusal.description)
            error != null -> RuleOutcome.Failed(error.toRuleFailure(), error.description)
            else -> RuleOutcome.Saved
        }
    }

    /** Uploads [bytes] and has the server check them without storing a script. */
    private suspend fun upload(
        account: MailAccount,
        bytes: ByteArray,
    ): UploadedScript {
        val blob = account.connection.upload(account.id, bytes, SIEVE_MEDIA_TYPE)
        return UploadedScript(blob.blobId, account.connection.call(SieveValidateMethod(account.id, blob.blobId)))
    }

    private class UploadedScript(
        val blobId: String,
        val refusal: SetError?,
    )

    private companion object {
        val SCRIPT_PROPERTIES = listOf("id", "name", "blobId", "isActive")
    }
}

private fun List<SieveScriptObject>.runsOther(scriptId: String): Boolean =
    runningRules.let { it != null && it.id != scriptId }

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

private const val MAX_SCRIPT_BYTES = 1024L * 1024
