package com.otusfoss.mail.core.mail

/**
 * Keeps an account's folder rules running while its vacation reply is on. Some servers run one
 * script at a time and turn the reply into a script of its own, which would stop the rules.
 */
internal interface RulesBesideReply {
    /** Whether [account] has no running rules, or its server can run them beside the reply. */
    suspend fun canRun(account: MailAccount): Boolean

    /**
     * Prepares the running rules of [account], calls [turnOn], and checks that the rules still run.
     * True when the reply was turned on and they do. When they stopped and cannot be started again
     * beside the reply, calls [turnOff] and starts them without it.
     */
    suspend fun keepRunning(
        account: MailAccount,
        turnOn: suspend () -> Boolean,
        turnOff: suspend () -> Unit,
    ): Boolean
}
