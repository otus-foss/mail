package com.otusfoss.mail.feature.inbox.data

import com.otusfoss.core.jmap.JmapConnections
import com.otusfoss.core.jmap.JmapException
import com.otusfoss.core.jmap.login.JmapLogin
import com.otusfoss.core.jmap.login.LoginStoreException
import com.otusfoss.mail.core.cache.CacheStorageException
import com.otusfoss.mail.core.cache.MailCache
import com.otusfoss.mail.core.cache.withAccount
import com.otusfoss.mail.core.mail.mailAccount
import com.otusfoss.mail.core.mail.toMailFailure
import com.otusfoss.mail.core.mailbox.MailboxRole
import com.otusfoss.mail.core.mailbox.Mailboxes
import com.otusfoss.mail.core.messages.data.EmailChangeQueue
import com.otusfoss.mail.core.messages.data.ListingPage
import com.otusfoss.mail.core.messages.data.ServerSites
import com.otusfoss.mail.core.messages.data.WaitingMail
import com.otusfoss.mail.core.messages.data.merged
import com.otusfoss.mail.core.messages.data.mergedByThread
import com.otusfoss.mail.core.messages.data.receivedAt
import com.otusfoss.mail.core.messages.domain.MailMessage
import com.otusfoss.mail.core.messages.domain.MailScope
import com.otusfoss.mail.core.messages.domain.TypeFacet
import com.otusfoss.mail.core.messages.domain.WaitingDraft
import com.otusfoss.mail.feature.inbox.domain.InboxSearch
import com.otusfoss.mail.feature.inbox.domain.InboxSnapshot
import com.otusfoss.mail.feature.inbox.domain.InboxStorage
import com.otusfoss.mail.feature.inbox.domain.InboxStorageException
import com.otusfoss.mail.feature.inbox.domain.MailQuery
import com.otusfoss.mail.feature.inbox.domain.MailSource
import com.otusfoss.mail.feature.inbox.domain.UnavailableAccount
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import kotlinx.datetime.TimeZone
import kotlin.time.Clock
import kotlin.time.Instant

/**
 * Loads all or named mailboxes of each login, or chosen folders, through [cache]: a load brings the
 * cache up to date with the server and then reads the lists from it, so [cached] shows the same
 * rows without the server. Logins load in parallel and fail alone; a failed login still shows what
 * the cache holds. Each list loads [limit] conversations at a time. [sites] holds each login's
 * server domain, which a sender's DMARC result must come from to show a brand logo; a load finds
 * it, and the cached list reads only what is already known. Each load of a login runs inside
 * the change queue's sync of it (see [EmailChangeQueue.syncing]), so [waiting] marks and moves go
 * first and still show after it. The lists read the folders [mailboxes] keeps. The drafts that
 * wait on the device show in each login's Drafts list, and a load first stores them on the server.
 */
class JmapMailSource(
    private val connections: JmapConnections,
    private val cache: MailCache,
    private val waiting: WaitingMail,
    private val mailboxes: Mailboxes,
    private val limit: Int = DEFAULT_LIMIT,
    private val zone: () -> TimeZone = { TimeZone.currentSystemDefault() },
    private val sites: ServerSites = ServerSites { null },
) : MailSource {
    private val clock: Clock = Clock.System
    private val counts = JmapMailCounts(connections, mailboxes, zone, clock)
    private val finder = JmapMailSearch(connections, cache, waiting, mailboxes, zone, sites, clock)

    override suspend fun messages(scope: MailScope): InboxSnapshot = messages(scope, MailQuery())

    override suspend fun messages(
        scope: MailScope,
        query: MailQuery,
    ): InboxSnapshot = load(scope, query, refreshDrafts = true) { refresh(it) }

    override suspend fun more(
        scope: MailScope,
        query: MailQuery,
    ): InboxSnapshot = load(scope, query, refreshDrafts = false) { more(it) }

    override suspend fun count(
        scope: MailScope,
        query: MailQuery,
    ): Long? {
        if (query.filters.clientOnly) return deviceCount(scope, query)
        val total = counts.count(connections.loginsReading(scope), scope, query)
        // A server that ignores `header` conditions finds no newsletters, so the device counts them; see cachedPages.
        val newsletters = TypeFacet.Newsletters in query.filters.types
        return if (total == 0L && newsletters) deviceCount(scope, query) ?: total else total
    }

    override suspend fun cached(
        scope: MailScope,
        query: MailQuery,
    ): InboxSnapshot =
        cacheErrors {
            snapshot(
                connections.loginsReading(scope),
                scope,
                query,
                clock.now(),
                unavailable = emptyList(),
            ) { sites.known(it.id) }
        }

    override fun narrowed(
        shown: List<MailMessage>,
        query: MailQuery,
    ): List<MailMessage>? = shown.narrowedTo(query, clock.now(), zone())

    override suspend fun search(
        scope: MailScope,
        query: MailQuery,
        search: InboxSearch,
        limit: Int,
    ): InboxSnapshot =
        cacheErrors {
            finder.find(connections.loginsReading(scope), ServerSearch(scope, query, search, limit))
        }

    /** Runs [sync] for each login [scope] reads, then reads the lists from the cache. */
    private suspend fun load(
        scope: MailScope,
        query: MailQuery,
        refreshDrafts: Boolean,
        sync: suspend MailAccountLists.(ListingsOf) -> Unit,
    ): InboxSnapshot =
        cacheErrors {
            val selected = connections.loginsReading(scope)
            val now = clock.now()
            val failures =
                coroutineScope {
                    selected
                        .map { login ->
                            async { syncLogin(login, scope, query, now, refreshDrafts, sync) }
                        }.awaitAll()
                }
            snapshot(selected, scope, query, now, failures.filterNotNull(), sites::find)
        }

    /** Why [login] could not be brought up to date, or null when it was or the query reads none of it. */
    private suspend fun syncLogin(
        login: JmapLogin,
        scope: MailScope,
        query: MailQuery,
        now: Instant,
        refreshDrafts: Boolean,
        sync: suspend MailAccountLists.(ListingsOf) -> Unit,
    ): UnavailableAccount? {
        val conditions = emailConditions(query, login.id, now, zone()) ?: return null
        return try {
            cache.withAccount(login.id) { accountCache ->
                val lists =
                    MailAccountLists(connections.mailAccount(login), mailboxes, accountCache, limit) {
                        clock.now().toEpochMilliseconds()
                    }
                val waitingBefore = waiting.draftIds(login.id)
                waiting.drafts?.flush(login.id)
                val draftsFlushed =
                    refreshDrafts && waitingBefore.isNotEmpty() &&
                        (waitingBefore - waiting.draftIds(login.id)).isNotEmpty()
                waiting.changes.syncing(login.id) {
                    lists.sync { folders ->
                        val requested = scope.listingQueries(folders, login.id, query, conditions)
                        if (draftsFlushed) {
                            (requested + DRAFTS_SCOPE.listingQueries(folders, login.id, MailQuery(), emptyList()))
                                .distinctBy { it.key }
                        } else {
                            requested
                        }
                    }
                }
                null
            }
        } catch (error: JmapException) {
            UnavailableAccount(login.name, error.toMailFailure(), cache.syncedAt(login.id))
        }
    }

    /**
     * The cached rows of every selected login, merged so no list shows rows past where another
     * list with more stops. A thread can be in several chosen mailboxes; it is listed once, with
     * all of their emails.
     */
    private suspend fun snapshot(
        selected: List<JmapLogin>,
        scope: MailScope,
        query: MailQuery,
        now: Instant,
        unavailable: List<UnavailableAccount>,
        siteOf: suspend (JmapLogin) -> String,
    ): InboxSnapshot {
        val local = zone()
        val pages =
            coroutineScope {
                selected
                    .map { login ->
                        async {
                            val folders = mailboxes.cached(login.id)
                            val view = CachedView(now, local, siteOf(login))
                            val drafts = waiting.draftsOf(login.id)
                            cache.withAccount(login.id) { it.cachedPages(login, folders, scope, query, view, drafts) }
                        }
                    }.awaitAll()
                    .flatten()
            }
        return pages.toSnapshot(query, unavailable, selected.count { query.reads(it.id) })
    }

    private companion object {
        const val DEFAULT_LIMIT = 50
        val DRAFTS_SCOPE = MailScope.Role(MailboxRole.Drafts)
    }
}

/**
 * These pages as one list in [query]'s order, with one row per thread. Merging every loaded row is
 * list-sized work, kept off the UI thread that asks for it.
 */
internal suspend fun List<ListingPage<ListedRow>>.toSnapshot(
    query: MailQuery,
    unavailable: List<UnavailableAccount>,
    accounts: Int,
): InboxSnapshot =
    withContext(Dispatchers.Default) {
        val merged = merged(query.filters.sort) { it.receivedAt }
        val messages =
            merged.rows
                .map { it.message }
                .groupBy { it.location.accountId }
                .values
                .flatMap { it.mergedByThread() }
                .filter(query.filters::keepsLoaded)
        InboxSnapshot(messages, unavailable, merged.hasMore, accounts)
    }

/**
 * The mail on the device for a choice the server cannot tell. With none of it there, the device
 * may just not have loaded it, so the count stays unknown rather than 0.
 */
private suspend fun JmapMailSource.deviceCount(
    scope: MailScope,
    query: MailQuery,
): Long? =
    cached(scope, query)
        .messages
        .size
        .takeIf { it > 0 }
        ?.toLong()

private suspend fun JmapConnections.loginsReading(scope: MailScope): List<JmapLogin> =
    try {
        savedLogins()
    } catch (error: LoginStoreException) {
        throw InboxStorageException(error)
    }.filter { scope.reads(it.id) }

internal suspend fun <T> cacheErrors(operation: suspend () -> T): T =
    try {
        operation()
    } catch (error: CacheStorageException) {
        throw InboxStorageException(error, InboxStorage.Cache)
    }

private suspend fun WaitingMail.draftsOf(loginId: String): List<WaitingDraft> = drafts?.list?.waiting(loginId).orEmpty()

private suspend fun WaitingMail.draftIds(loginId: String): Set<String> = draftsOf(loginId).map { it.id }.toSet()
