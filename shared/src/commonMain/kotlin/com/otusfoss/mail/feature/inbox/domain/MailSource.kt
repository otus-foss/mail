package com.otusfoss.mail.feature.inbox.domain

import com.otusfoss.mail.core.mail.MailFailure
import com.otusfoss.mail.core.messages.domain.MailMessage
import com.otusfoss.mail.core.messages.domain.MailScope
import com.otusfoss.mail.core.remoteimages.domain.MessageKey
import kotlin.time.Instant

/** An account that could not be loaded; [syncedAt] is when its cached mail last matched the server. */
data class UnavailableAccount(
    val name: String,
    val reason: MailFailure,
    val syncedAt: Instant? = null,
)

/** Messages from every connected account, and the accounts that could not be loaded. */
data class InboxSnapshot(
    val messages: List<MailMessage>,
    val unavailable: List<UnavailableAccount> = emptyList(),
    /** Whether older pages remain on the server, which [MailSource.more] loads. */
    val hasMore: Boolean = false,
    /** How many accounts this load asked, so [unavailable] can tell some of them from all. */
    val accounts: Int = 1,
    /** Mail [MailSource.rowsOf] was asked for that the server no longer has. */
    val gone: Set<MessageKey> = emptySet(),
)

interface MailSource {
    suspend fun messages(scope: MailScope): InboxSnapshot

    /** [scope]'s messages that [query] keeps, in its order. Sources without a server ignore the query. */
    suspend fun messages(
        scope: MailScope,
        query: MailQuery,
    ): InboxSnapshot = messages(scope)

    /**
     * [scope]'s messages as the device kept them from earlier loads, without asking the server, so
     * a page shows at once. A list starts with its first page after a restart, and [more] brings
     * the older ones. Empty when nothing was kept.
     */
    suspend fun cached(
        scope: MailScope,
        query: MailQuery,
    ): InboxSnapshot = InboxSnapshot(emptyList())

    /**
     * The ones of the [shown] messages that [query] keeps, at once and without reading anything, for
     * a filter's first frame. Null when the messages alone cannot tell.
     */
    fun narrowed(
        shown: List<MailMessage>,
        query: MailQuery,
    ): List<MailMessage>? = null

    /** The messages [messages] loaded, and the next page of each mailbox that has more. */
    suspend fun more(
        scope: MailScope,
        query: MailQuery,
    ): InboxSnapshot = messages(scope, query)

    /**
     * From now on [cached] and [messages] give every row the device has of this list, not only
     * those shown since the app started, such as for a search or to return to a place far down. When
     * not [on], a list that has not loaded from the server meanwhile shows in pages again.
     * [fromStart] also takes a list that grew back to its first page, whose length this then gives.
     */
    fun showWhole(
        scope: MailScope,
        query: MailQuery,
        on: Boolean = true,
        fromStart: Boolean = false,
    ): Int? = null

    /**
     * The newest [limit] messages of each account in [scope] that the server finds for [query] and
     * the text, senders, dates, and files of [search]. Empty for a source without a server, which
     * leaves the search to the mail already loaded.
     */
    suspend fun search(
        scope: MailScope,
        query: MailQuery,
        search: InboxSearch,
        limit: Int,
    ): InboxSnapshot = InboxSnapshot(emptyList())

    /**
     * The rows of the conversations that hold [mails], from whatever folder they are in; only what
     * the device has while [cached]. A load from the server brings the device's mail up to date
     * first. A caller whose own list has just done so sets [listed], which asks only for the mail
     * the device lacks. Mail in Trash or Spam alone gives no row. A failed request says nothing
     * about the mail it asked for, and its account is named as unavailable.
     */
    suspend fun rowsOf(
        mails: Set<MessageKey>,
        cached: Boolean,
        listed: Boolean = false,
    ): InboxSnapshot = InboxSnapshot(emptyList())

    /** How many messages of [scope] [query] keeps; null when the source cannot count them. */
    suspend fun count(
        scope: MailScope,
        query: MailQuery,
    ): Long? = null
}

/** Local storage failed. Existing inbox data should be retained until the user retries. */
class InboxStorageException(
    cause: Throwable,
    val storage: InboxStorage = InboxStorage.Accounts,
) : Exception("Inbox storage is unavailable.", cause)

enum class InboxStorage { Accounts, Cache }
