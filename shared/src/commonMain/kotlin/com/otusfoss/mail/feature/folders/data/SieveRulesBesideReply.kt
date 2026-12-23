package com.otusfoss.mail.feature.folders.data

import com.otusfoss.core.jmap.jmapCallOr
import com.otusfoss.mail.core.mail.MailAccount
import com.otusfoss.mail.core.mail.RulesBesideReply
import com.otusfoss.mail.feature.folders.domain.RuleSupport

/**
 * Keeps the rules script running on Stalwart, which runs one script at a time. From 1.2 on, turning
 * the vacation reply on makes `managed` the running script unless the one that runs includes it, so
 * the rules get that include first.
 */
internal class SieveRulesBesideReply(
    private val scripts: RuleScripts,
) : RulesBesideReply {
    override suspend fun canRun(account: MailAccount): Boolean {
        val support = ruleSupport(account) ?: return true
        val listed = scripts.list(account).list
        return listed.runningRules == null || support.runsBesideReply(listed)
    }

    override suspend fun keepRunning(
        account: MailAccount,
        turnOn: suspend () -> Boolean,
        turnOff: suspend () -> Unit,
    ): Boolean {
        val support = ruleSupport(account)
        val running = support?.let { scripts.list(account).list.runningRules }
        if (support == null || running == null) return turnOn()
        val prepared = run(account, support, running.id)
        return prepared != null && turnOnBeside(account, support, prepared, turnOn, turnOff)
    }

    /** Turns the reply on beside the script [prepared], or off again when that script stops for it. */
    private suspend fun turnOnBeside(
        account: MailAccount,
        support: RuleSupport,
        prepared: String,
        turnOn: suspend () -> Boolean,
        turnOff: suspend () -> Unit,
    ): Boolean {
        // Null when the answer never came, so the reply may be on all the same.
        val on = jmapCallOr<Boolean?>(null) { turnOn() }
        if (on == false) return false
        val stillRun = jmapCallOr(false) { stillRun(account, support, prepared) }
        if (!stillRun) {
            // Each on its own, so the rules start again even when the reply could not be turned off.
            jmapCallOr(Unit) { turnOff() }
            jmapCallOr(false) { scripts.activate(account, prepared) }
        }
        return on == true && stillRun
    }

    /** Whether the script [scriptId] runs after the reply was turned on, starting it again when it stopped. */
    private suspend fun stillRun(
        account: MailAccount,
        support: RuleSupport,
        scriptId: String,
    ): Boolean = runs(account, scriptId) || run(account, support, scriptId)?.let { runs(account, it) } == true

    private suspend fun runs(
        account: MailAccount,
        scriptId: String,
    ): Boolean {
        val running = scripts.list(account).list.runningRules
        return running?.id == scriptId
    }

    /** The script that runs the rules of [scriptId] beside the reply; null when the server or the script cannot. */
    private suspend fun run(
        account: MailAccount,
        support: RuleSupport,
        scriptId: String,
    ): String? =
        try {
            scripts.runWithManaged(account, support, scriptId)
        } catch (_: UnwritableRuleText) {
            null
        }
}
