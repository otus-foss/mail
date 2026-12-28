package com.otusfoss.mail.core.messages.domain

/** Saves drafts to an account's Drafts folder; [DraftSender] sends them. */
interface DraftRepository {
    /** Addresses the account may send from, from JMAP Identity/get; empty when the server has none. */
    suspend fun identities(accountId: String): List<SendIdentity>

    /** Whether the last [identities] of [accountId] came back empty because its server gave no answer. */
    fun identitiesMissing(accountId: String): Boolean = false

    /** The [identities] the device kept from the last load, without asking the server; empty before one. */
    suspend fun keptIdentities(accountId: String): List<SendIdentity> = emptyList()

    /**
     * Stores [draft] in the Drafts folder, replacing its earlier copy, and returns the new Email id.
     * A failed result holds a [DraftException] and leaves the earlier copy in place.
     */
    suspend fun save(draft: Draft): Result<String>

    /**
     * Keeps [draft] on the device for a later try, as when a save fails that no page is left to
     * report, and returns its id there; null where drafts are not kept on the device.
     */
    suspend fun keep(draft: Draft): String? = null

    /**
     * Runs [use] with the id the draft [emailId] has now, which differs once a draft kept on the
     * device reached the server. The draft gets no other id until [use] returns.
     */
    suspend fun withCurrentId(
        accountId: String,
        emailId: String,
        use: suspend (emailId: String) -> Unit,
    ) = use(emailId)

    /**
     * Whether [emailId] is still a draft: another client may have sent it since, which keeps its id
     * (RFC 8621, section 7.5). False when it is gone. A failed result holds a [DraftException].
     */
    suspend fun isDraft(
        accountId: String,
        emailId: String,
    ): Result<Boolean> = Result.success(true)

    /** Destroys the saved copy [emailId] of a draft. A failed result holds a [DraftException]. */
    suspend fun discard(
        accountId: String,
        emailId: String,
    ): Result<Unit>
}
