package com.otusfoss.mail.feature.inbox.data

import com.otusfoss.core.jmap.ChangesMethod
import com.otusfoss.core.jmap.ChangesResult
import com.otusfoss.core.jmap.GetMethod
import com.otusfoss.core.jmap.GetResult
import com.otusfoss.core.jmap.JmapCall
import com.otusfoss.core.jmap.JmapConnection
import com.otusfoss.core.jmap.JmapIds
import com.otusfoss.core.jmap.JmapResponse
import com.otusfoss.core.jmap.JmapType
import com.otusfoss.mail.core.cache.CacheKind
import com.otusfoss.mail.core.cache.CacheStorageException
import com.otusfoss.mail.core.cache.CacheWrite
import com.otusfoss.mail.core.cache.MailCache
import com.otusfoss.mail.core.mail.EmailType
import com.otusfoss.mail.core.mail.MailAccount
import com.otusfoss.mail.core.mail.ThreadType
import com.otusfoss.mail.core.mail.unlessCannotFollow
import com.otusfoss.mail.core.mail.unlessRefused
import com.otusfoss.mail.core.mailbox.MailFolder
import com.otusfoss.mail.core.mailbox.Mailboxes
import com.otusfoss.mail.core.messages.data.CallGroup
import com.otusfoss.mail.core.messages.data.EMAIL_STATE
import kotlin.time.Instant

/**
 * What changed in one type's objects since the saved state (RFC 8620, section 5.2). [changed]
 * holds created and updated ids. With [reset], the cached objects of the type can no longer be
 * patched and are dropped: there was no saved state, the server could not calculate the changes,
 * or there were too many of them. [state] is the one to save, null when the server gave none.
 */
internal data class ObjectChanges(
    val state: String?,
    val changed: Set<String> = emptySet(),
    val destroyed: Set<String> = emptySet(),
    val reset: Boolean = false,
) {
    fun then(page: ChangesResult): ObjectChanges =
        copy(
            state = page.newState,
            changed = changed + page.created + page.updated - page.destroyed.toSet(),
            destroyed = destroyed + page.destroyed,
        )

    /** Leaves [kinds] as the server has them now, short of the objects fetched again. */
    fun applyTo(
        write: CacheWrite,
        vararg kinds: CacheKind,
    ) {
        kinds.forEach { kind -> if (reset) write.clear(kind) else write.remove(kind, changed + destroyed) }
    }

    companion object {
        /** Nothing changed, for loads that only add pages. */
        val NONE = ObjectChanges(state = null)
    }
}

/** A login's mailboxes and what changed in its emails and threads, as one request found them. */
internal class MailChanges(
    val mailboxes: List<MailFolder>,
    val emails: ObjectChanges,
    val threads: ObjectChanges,
    /** The answers to the lists asked for in the same request, in their order. */
    val listings: List<Listing?>,
)

/**
 * The `Email/changes` and `Thread/changes` since the login's saved states, in one request with the
 * calls that bring [mailboxes] up to date. Empty `/get` calls give the current states, used when
 * there is nothing to start from. [lists] share the request. Further pages of changes take a
 * request each, up to [MAX_PAGES].
 */
internal suspend fun MailAccount.mailChanges(
    mailboxes: Mailboxes,
    cache: MailCache,
    lists: List<CallGroup<Listing?>>,
): MailChanges {
    val emailState = cache.value(login.id, EMAIL_STATE)
    val threadState = cache.value(login.id, THREAD_STATE)
    lateinit var emailsNow: JmapCall<GetResult<*>>
    lateinit var threadsNow: JmapCall<GetResult<*>>
    var emailChanges: JmapCall<ChangesResult>? = null
    var threadChanges: JmapCall<ChangesResult>? = null
    lateinit var listReaders: List<(JmapResponse) -> Listing?>
    val (folders, response) =
        mailboxes.sendFresh(this, reportStorage = true) {
            emailsNow = call(GetMethod(EmailType, id, JmapIds.Of(emptyList()), listOf("id")))
            threadsNow = call(GetMethod(ThreadType, id, JmapIds.Of(emptyList())))
            emailChanges = emailState?.let { call(ChangesMethod(EmailType, id, it, MAX_CHANGES)) }
            threadChanges = threadState?.let { call(ChangesMethod(ThreadType, id, it, MAX_CHANGES)) }
            listReaders = lists.map { it.add(this) }
        }
    return MailChanges(
        mailboxes = folders,
        emails = connection.objectChanges(EmailType, id, response, emailsNow, emailChanges),
        threads = connection.objectChanges(ThreadType, id, response, threadsNow, threadChanges),
        listings = listReaders.map { it(response) },
    )
}

/** Saves [changes]: the removal of changed and destroyed objects, and the states. */
internal fun CacheWrite.saveChanges(changes: MailChanges) {
    changes.emails.applyTo(this, CacheKind.Email, CacheKind.Member)
    changes.threads.applyTo(this, CacheKind.Thread)
    putValue(EMAIL_STATE, changes.emails.state)
    putValue(THREAD_STATE, changes.threads.state)
}

/**
 * The changes of [type] from the [first] `/changes` page on, or a reset to the state of [now]
 * without one. Any refusal of a `/changes` call, `cannotCalculateChanges` or not, means the cache
 * cannot be patched, so it starts over.
 */
private suspend fun JmapConnection.objectChanges(
    type: JmapType<*>,
    accountId: String,
    response: JmapResponse,
    now: JmapCall<GetResult<*>>,
    first: JmapCall<ChangesResult>?,
): ObjectChanges =
    first
        ?.let { call -> unlessCannotFollow { response[call] } }
        ?.let { page -> followChanges(type, accountId, page) }
        ?: ObjectChanges(state = unlessRefused { response[now] }?.state?.ifEmpty { null }, reset = true)

/** Every page of changes from [first] on; null when the server refuses one or has too many. */
private suspend fun JmapConnection.followChanges(
    type: JmapType<*>,
    accountId: String,
    first: ChangesResult,
): ObjectChanges? {
    var page = first
    var changes = ObjectChanges(state = null).then(page)
    var pages = 1
    while (page.hasMoreChanges && pages < MAX_PAGES) {
        page = unlessCannotFollow { call(ChangesMethod(type, accountId, page.newState, MAX_CHANGES)) } ?: return null
        changes = changes.then(page)
        pages++
    }
    return changes.takeUnless { page.hasMoreChanges }
}

/** When [loginId]'s cache last matched the server; null before the first sync or when unreadable. */
internal suspend fun MailCache.syncedAt(loginId: String): Instant? =
    try {
        value(loginId, SYNCED_AT)?.toLongOrNull()?.let(Instant::fromEpochMilliseconds)
    } catch (expected: CacheStorageException) {
        null
    }

/** The saved-value key of the state the cached threads match. */
private const val THREAD_STATE = "state:Thread"

/** The saved-value key of the time, in epoch milliseconds, the cache last matched the server. */
internal const val SYNCED_AT = "synced:at"

/** Changes asked for per call; the server may send fewer (RFC 8620, section 5.2). */
private const val MAX_CHANGES = 500

/** After this many pages, fetching the lists again costs less than reading more changes. */
private const val MAX_PAGES = 4
