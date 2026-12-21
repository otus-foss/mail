package com.otusfoss.mail.feature.folders.data

import com.otusfoss.core.jmap.GetMethod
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
    /** The scripts and their state, the folders, and the plan, which reads script text as needed. */
    suspend fun read(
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

    /** Saves the rules [edit] makes from the current ones, read again so no caller can skip the guards. */
    suspend fun write(
        account: MailAccount,
        loaded: AccountFolderRules,
        support: RuleSupport,
        replaceEdits: Boolean,
        edit: (List<MailRule>) -> List<MailRule>,
    ): RuleOutcome {
        val state = loaded.script?.state
        return when (val built = build(account, support, edit)) {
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
        when (val built = build(account, support) { rules }) {
            is BuiltScript.Refused -> {
                RuleCheck.Unchecked
            }

            is BuiltScript.Ready -> {
                upload(account, built.bytes).refusal?.let { RuleCheck.Refused(it.description) } ?: RuleCheck.Fine
            }
        }

    /** The script with the rules [edit] makes from the stored ones, or why it cannot be written. */
    private suspend fun build(
        account: MailAccount,
        support: RuleSupport,
        edit: (List<MailRule>) -> List<MailRule>,
    ): BuiltScript {
        val read = read(account, support)
        val plan = read.plan
        val current = plan?.storedRules(read.folders)
        return when {
            plan == null || current == null -> {
                BuiltScript.Refused(RuleFailure.VacationActive)
            }

            plan.newer || current.unreadable -> {
                BuiltScript.Refused(RuleFailure.NewerVersion)
            }

            else -> {
                val next = current.edited(edit(current.rules.mapNotNull { it.rule }), today())
                read.scriptWith(plan, next, support, zone())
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
        const val MAX_SCRIPT_BYTES = 1024L * 1024
        val SCRIPT_PROPERTIES = listOf("id", "name", "blobId", "isActive")
    }
}
