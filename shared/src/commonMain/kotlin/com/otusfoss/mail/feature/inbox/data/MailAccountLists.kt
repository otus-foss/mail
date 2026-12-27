package com.otusfoss.mail.feature.inbox.data

import com.otusfoss.core.jmap.JmapFilter
import com.otusfoss.core.jmap.QueryMethod
import com.otusfoss.mail.core.cache.CacheKind
import com.otusfoss.mail.core.cache.MailCache
import com.otusfoss.mail.core.mail.EmailObject
import com.otusfoss.mail.core.mail.EmailType
import com.otusfoss.mail.core.mail.MailAccount
import com.otusfoss.mail.core.mail.ThreadObject
import com.otusfoss.mail.core.mail.objects
import com.otusfoss.mail.core.mailbox.MailFolder
import com.otusfoss.mail.core.mailbox.Mailboxes
import com.otusfoss.mail.core.messages.data.WantedMail
import com.otusfoss.mail.core.messages.data.boxes
import com.otusfoss.mail.core.messages.data.fetchMail
import com.otusfoss.mail.core.messages.data.memberIds
import com.otusfoss.mail.core.messages.data.saveMail
import com.otusfoss.mail.core.messages.domain.FilterSort
import kotlinx.serialization.json.JsonPrimitive

/** The lists a load keeps for a login, given its mailboxes. */
internal typealias ListingsOf = (List<MailFolder>) -> List<ListingQuery>

/** One login's mail [account], its kept [mailboxes], and how many rows of its lists show. */
internal class MailAccountLists(
    private val account: MailAccount,
    private val mailboxes: Mailboxes,
    private val cache: MailCache,
    private val lengths: ListLengths,
    private val now: () -> Long,
) {
    private val connection = account.connection
    private val accountId = account.id
    private val loginId = account.login.id
    private val page = lengths.page

    /**
     * Brings the login's cache up to date: the changes since the saved states, then each list of
     * [listingsOf], by its changes where the server can say them, or again, as long as this
     * process shows it and at least a page, then only the rows and threads the cache lacks or that
     * changed. The lists of the mailboxes the cache knows are asked for with the changes, where
     * one request holds both.
     */
    suspend fun refresh(listingsOf: ListingsOf) {
        val expected = cache.listPages(loginId, listingsOf(mailboxes.cached(loginId)), lengths)
        val early = expected.takeIf { it.requests.size <= connection.session().callBatch - SYNC_CALLS }
        val changes = account.mailChanges(mailboxes, cache, early?.refreshCalls(accountId, page).orEmpty())
        val answered =
            early
                ?.requests
                .orEmpty()
                .map { it.query.key }
                .zip(changes.listings)
                .toMap()
        val wanted = cache.listPages(loginId, listingsOf(changes.mailboxes), lengths)
        // A list that came back without an answer cannot follow its changes, so it loads again.
        val open = ListPages(wanted.requests.filter { answered[it.query.key] == null }, wanted.saved - answered.keys)
        val loaded =
            open.requests
                .map { it.query.key }
                .zip(connection.refreshPages(accountId, open, page))
                .toMap()
        val latest = wanted.requests.map { it.query.key }.associateWith { answered[it] ?: loaded.getValue(it) }
        val listings = connection.settled(accountId, latest, wanted)
        val shown =
            listings.mapValues { (key, listing) -> lengths.refreshed(loginId, key, wanted.saved[key], listing) }
        // New mail further down is fetched too, so scrolling offline later passes over none.
        val rows =
            listings.flatMap { (key, listing) ->
                val known = wanted.saved[key]?.ids.orEmpty()
                listing.ids.take(shown.getValue(key)) + (listing.ids - known.toSet())
            }
        store(listings, rows.toSet(), changes)
        shown.forEach { (key, rows) -> lengths.show(loginId, key, rows) }
    }

    /**
     * Adds the next page to each list of [listingsOf] that has more, after its last row still in
     * its mailbox (see [nextPages]). A list the cache does not hold, such as one dropped to make
     * room for newer ones, loads its first page. Only a login without cached mailboxes refreshes.
     * Lists that [older] rows from the device already made longer only load what mail those lack.
     */
    suspend fun more(
        older: Map<String, OlderRows>,
        listingsOf: ListingsOf,
    ) {
        val queries = listingsOf(mailboxes.cached(loginId))
        if (queries.isEmpty()) return refresh(listingsOf)
        val saved = cache.listings(loginId, queries)
        val shown = saved.mapValues { (key, listing) -> lengths.shown(loginId, key, listing) }
        val growing = queries.filter { it.key !in older && shown[it.key]?.hasMore != false }
        val listings = growing.map { it.key }.zip(nextPages(growing, saved, shown)).toMap()
        val rows = listings.mapValues { (_, listing) -> listing.ids.take(listing.listed ?: listing.ids.size) }
        val added = rows.flatMap { (key, ids) -> ids - shown[key]?.ids.orEmpty().toSet() }
        store(listings, (added + older.values.flatMap { it.ids }).toSet(), changes = null)
        rows.forEach { (key, ids) -> lengths.show(loginId, key, ids.size) }
        older.forEach { (key, rows) -> lengths.show(loginId, key, rows.shown + rows.ids.size) }
    }

    /**
     * The first [page] rows [filter] finds, in one `Email/query` over all of its mailboxes, without
     * a total, which costs a server more than the rows. They are not kept as a list, so searches
     * tried once take no room; see [keep] for their mail.
     */
    suspend fun find(
        filter: JmapFilter,
        sort: FilterSort,
        conversations: Boolean,
    ): Listing {
        val collapse = mapOf("collapseThreads" to JsonPrimitive(conversations))
        val found = connection.call(QueryMethod(EmailType, accountId, filter, receivedOrder(sort), page, collapse))
        val applied = found.limit?.toInt()?.coerceAtMost(page) ?: page
        return Listing(found.ids, hasMore = found.ids.size >= applied)
    }

    /** Whether the cache lacks any of the mail [rowIds] need, which [keep] then loads. */
    suspend fun lacks(rowIds: Set<String>): Boolean =
        !wantedMail(rowIds, ObjectChanges.NONE, ObjectChanges.NONE).isEmpty

    /** Loads and saves what [rowIds] need that the cache lacks. */
    suspend fun keep(rowIds: Set<String>) = store(emptyMap(), rowIds, changes = null)

    /**
     * Brings the login's cached mail up to date, as [refresh] does, unless it is [upToDate], and
     * the emails [ids] with their threads. Gives those of [ids] the server does not have.
     */
    suspend fun bring(
        ids: Set<String>,
        upToDate: Boolean = false,
    ): Set<String> {
        val changes = if (upToDate) null else account.mailChanges(mailboxes, cache, lists = emptyList())
        store(emptyMap(), ids, changes)
        return ids - held(CacheKind.Email, ids)
    }

    /**
     * Each of [queries] with its next page. A page starts after the list's last row the cache
     * still holds in the list's mailbox, so moving loaded rows away skips none. When no row is
     * left, or the server no longer finds it in the list, the list loads again from the start with
     * a page more; a list [saved] lacks loads its first page. Only the [shown] rows of a list count
     * as loaded, and the page covers the older ones the device can show with it.
     */
    private suspend fun nextPages(
        queries: List<ListingQuery>,
        saved: Map<String, Listing>,
        shown: Map<String, Listing>,
    ): List<Listing> {
        val anchors = cache.lastKept(loginId, page, queries, shown)
        val anchored = queries.filter { it.key in anchors }
        val requests =
            anchored.map { query ->
                val older =
                    cache.olderRows(loginId, saved.getValue(query.key), shown.getValue(query.key).ids.size, page)
                PageRequest(query, limit = maxOf(page, older.ids.size), anchor = anchors.getValue(query.key))
            }
        val appended =
            anchored
                .zip(connection.queryPagesOrNull(accountId, requests)) { query, next ->
                    next?.let { query.key to shown.getValue(query.key).appended(it) }
                }.filterNotNull()
                .toMap()
        val restarted = queries.filter { it.key !in appended }
        val reloads = restarted.map { PageRequest(it, limit = page + (shown[it.key]?.ids?.size ?: 0)) }
        val reloaded = restarted.map { it.key }.zip(connection.queryPages(accountId, reloads)).toMap()
        return queries.map { query ->
            val listing = appended[query.key] ?: reloaded.getValue(query.key)
            listing.over(saved[query.key], shown[query.key]?.ids.orEmpty().size)
        }
    }

    /** Fetches what [rowIds] need and saves it with [listings] and [changes] in one write. */
    private suspend fun store(
        listings: Map<String, Listing>,
        rowIds: Set<String>,
        changes: MailChanges?,
    ) {
        val wanted = wantedMail(rowIds, changes?.emails ?: ObjectChanges.NONE, changes?.threads ?: ObjectChanges.NONE)
        val fetched = connection.fetchMail(accountId, wanted)
        val use = cache.listingUse(loginId)
        cache.write(loginId) {
            if (changes != null) {
                saveChanges(changes)
                putValue(SYNCED_AT, now().toString())
            }
            saveMail(fetched)
            putListings(listings, use, now())
        }
    }

    /**
     * What [rowIds] need that the cache lacks or that [emails] and [threads] say changed. Every
     * cached email or thread that changed is read again too, so other lists stay current.
     */
    private suspend fun wantedMail(
        rowIds: Set<String>,
        emails: ObjectChanges,
        threads: ObjectChanges,
    ): WantedMail {
        // Without the old emails, the rows' thread calls bring every thread and member again.
        if (emails.reset) return WantedMail(rowIds)
        val held = cache.objects(loginId, CacheKind.Email, EmailObject.serializer(), rowIds - emails.changed)
        val rowThreads =
            held.values
                .map { it.threadId }
                .filter { it.isNotEmpty() }
                .toSet()
        val heldThreads =
            if (threads.reset) {
                emptyMap()
            } else {
                cache.objects(loginId, CacheKind.Thread, ThreadObject.serializer(), rowThreads - threads.changed)
            }
        // A thread mostly holds its own row, which was just read.
        val memberIds = heldThreads.values.flatMap { it.emailIds }.toSet() - emails.changed - held.keys
        val unheldMembers = memberIds - held(CacheKind.Member, memberIds)
        val changedThreads = if (threads.reset) emptySet() else held(CacheKind.Thread, threads.changed)
        return WantedMail(
            rows = rowIds - held.keys + held(CacheKind.Email, emails.changed),
            threads = rowThreads - heldThreads.keys + changedThreads,
            members = unheldMembers - held(CacheKind.Email, unheldMembers) + held(CacheKind.Member, emails.changed),
        )
    }

    private suspend fun held(
        kind: CacheKind,
        ids: Set<String>,
    ): Set<String> = if (ids.isEmpty()) emptySet() else cache.read(loginId, kind, ids).keys
}

/** The most calls that bring the mailboxes, emails, and threads up to date in one request. */
private const val SYNC_CALLS = 7

/**
 * This listing with [next], the page after one of its rows, added. The page repeats rows the
 * listing has when its anchor was not the last row, such as after a move the server has not taken
 * yet. The ids only follow later changes when the page came from the same query state.
 */
private fun Listing.appended(next: Listing): Listing =
    Listing((ids + next.ids).distinct(), next.hasMore, next.queryState.takeIf { it == queryState })

/**
 * The last row of each [saved] listing of [queries] whose cached email is still in one of the
 * list's mailboxes, looked for among the listing's last [page] of rows.
 */
private suspend fun MailCache.lastKept(
    loginId: String,
    page: Int,
    queries: List<ListingQuery>,
    saved: Map<String, Listing>,
): Map<String, String> {
    val rowIds = queries.flatMap { saved[it.key]?.ids.orEmpty().takeLast(page) }.toSet()
    val held = objects(loginId, CacheKind.Email, EmailObject.serializer(), rowIds)

    fun ListingQuery.holds(id: String) = held[id]?.boxes.orEmpty().any { it in mailboxIds }
    return queries
        .mapNotNull { query -> saved[query.key]?.ids?.lastOrNull(query::holds)?.let { query.key to it } }
        .toMap()
}
