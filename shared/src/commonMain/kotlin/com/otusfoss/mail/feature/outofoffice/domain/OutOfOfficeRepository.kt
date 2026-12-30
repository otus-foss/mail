package com.otusfoss.mail.feature.outofoffice.domain

/** Reads and saves the automatic reply each account's server sends. */
interface OutOfOfficeRepository {
    /** The accounts whose server can reply automatically, in the user's order. */
    suspend fun replies(): List<AccountReply>

    /** The account's reply as the server has it now, or null when it can't be read. */
    suspend fun reply(accountId: String): OutOfOfficeReply?

    /** Whether the account's folder rules keep running while its reply is on. */
    suspend fun keepsRules(accountId: String): Boolean

    /**
     * Saves what changed from [saved] to [reply]. True once the server has it, and, for a reply
     * that is on, once the account's folder rules are known to run beside it.
     */
    suspend fun save(
        accountId: String,
        saved: OutOfOfficeReply,
        reply: OutOfOfficeReply,
    ): Boolean
}

/** An account that can reply automatically; [reply] is null while it can't be read. */
data class AccountReply(
    val accountId: String,
    val accountName: String,
    val reply: OutOfOfficeReply?,
)
