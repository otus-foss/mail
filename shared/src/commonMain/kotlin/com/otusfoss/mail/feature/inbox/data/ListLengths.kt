package com.otusfoss.mail.feature.inbox.data

import com.otusfoss.core.jmap.JmapConnection
import com.otusfoss.mail.core.cache.CacheKind
import com.otusfoss.mail.core.cache.MailCache
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update

/**
 * How many rows of each saved list this process shows. The cache keeps every row a list ever
 * loaded, for scrolling offline, but a new process starts a list with its first [page], so a start
 * or a refresh does not pay for how far the user once scrolled.
 */
internal class ListLengths(
    val page: Int,
    private val ownFolders: () -> Boolean = { false },
) {
    private val lengths = MutableStateFlow(emptyMap<Pair<String, String>, Int>())

    /** The rows of the saved [listing] that show, which has more when older ones are left out. */
    fun shown(
        loginId: String,
        key: String,
        listing: Listing,
    ): Listing {
        val length = maxOf(lengths.value[loginId to key] ?: page, across(loginId, key))
        return if (listing.ids.size <= length) listing else listing.copy(ids = listing.ids.take(length), hasMore = true)
    }

    /** The most rows a list of several folders showed: creating or deleting a folder makes it a new list. */
    fun across(
        loginId: String,
        key: String,
    ): Int {
        fun several(list: String) = unfilteredMailboxes(list, key.substringBefore('{')).size > 1
        if (!several(key) || !ownFolders()) return 0
        val mine = lengths.value.filterKeys { (login, list) -> login == loginId && several(list) }
        return mine.values.filter { it < Int.MAX_VALUE }.maxOrNull() ?: 0
    }

    fun show(
        loginId: String,
        key: String,
        rows: Int,
    ) = lengths.update { it + ((loginId to key) to rows) }

    /** Shows all the device knows of the lists [keys]. */
    fun showAll(
        loginId: String,
        keys: List<String>,
    ) = keys.forEach { show(loginId, it, Int.MAX_VALUE) }

    /**
     * How many rows of [now] show after a refresh of the list [key], saved as [before]: those the
     * server just listed, or when it only told the changes, all down to the last one shown before.
     */
    fun refreshed(
        loginId: String,
        key: String,
        before: Listing?,
        now: Listing,
    ): Int {
        val shown = before?.let { shown(loginId, key, it) }?.ids.orEmpty()
        return when {
            now.listed != null -> now.listed
            shown.size == before?.ids.orEmpty().size -> now.ids.size
            else -> maxOf(page, now.ids.indexOfLast(shown.toSet()::contains) + 1)
        }
    }
}

/**
 * This listing, just loaded in place of the first [shown] rows of [saved], followed by the older
 * rows of [saved], which stay for scrolling offline. Those may have changed since, so the listing
 * then has no query state. It is open when the server could follow it once it listed all of it, or
 * when none of the rows it listed is a saved one, so new mail may be missing before the older rows.
 */
internal fun Listing.over(
    saved: Listing?,
    shown: Int,
): Listing {
    val fresh = copy(listed = ids.size)
    if (!hasMore || saved == null || saved.ids.size <= shown) return fresh
    val older = saved.ids.drop(saved.ids.indexOfLast(ids.toSet()::contains) + 1)
    return if (older.isEmpty()) {
        fresh
    } else {
        fresh.copy(
            ids = ids + older,
            queryState = null,
            open = queryState != null || ids.none(saved.ids.toSet()::contains),
        )
    }
}

/**
 * [listings] with each open one (see [Listing.open]) settled by one more request, for as many ids
 * as [pages] has of it on the device. It then shows as if the server had told the changes.
 */
internal suspend fun JmapConnection.settled(
    accountId: String,
    listings: Map<String, Listing>,
    pages: ListPages,
): Map<String, Listing> {
    val open = pages.requests.map { it.query }.filter { listings.getValue(it.key).open }
    val saved = open.map { pages.saved.getValue(it.key) }
    val requests = open.zip(saved) { query, listing -> PageRequest(query, limit = listing.ids.size) }
    val whole =
        queryPages(accountId, requests).zip(saved) { ids, listing ->
            // Saved rows past the limit stay only where they surely follow and cost no query state.
            val kept = ids.over(listing, shown = 0).takeUnless { it.open } ?: ids
            kept.copy(listed = null)
        }
    return listings + open.map { it.key }.zip(whole)
}

/**
 * Shows more of each list of [queries] from the rows the device has, and gives the next rows by
 * list. Rows show up to the first whose mail the device lacks, so no gap goes unseen. While
 * [certain], only of lists whose ids match a query state: the others may have a gap after the rows
 * the server just listed, so they ask it first.
 */
internal suspend fun MailCache.showOlder(
    loginId: String,
    queries: List<ListingQuery>,
    lengths: ListLengths,
    certain: Boolean,
): Map<String, OlderRows> =
    listings(loginId, queries)
        .filterValues { !certain || it.queryState != null }
        .mapValues { (key, saved) ->
            val shown = lengths.shown(loginId, key, saved).ids.size
            val older = olderRows(loginId, saved, shown, lengths.page)
            if (older.held > 0) lengths.show(loginId, key, shown + older.held)
            older
        }.filterValues { it.ids.isNotEmpty() }

/** Row [ids] a list had below the [shown] ones, of which the device has the mail of the first [held]. */
internal class OlderRows(
    val ids: List<String>,
    val shown: Int,
    val held: Int,
)

/**
 * The rows to add below the [shown] ones of [saved], none when it has no older ones: up to
 * [FIRST_PAGES] pages in all, then every one. A quiet category or an empty search stops after a few
 * pages without a match, and must have been through all the device has by then. A row the device
 * lacks ends them after a [page], since the server then sends its mail.
 */
internal suspend fun MailCache.olderRows(
    loginId: String,
    saved: Listing,
    shown: Int,
    page: Int,
): OlderRows {
    val end = if (shown < page * FIRST_PAGES) page * FIRST_PAGES else saved.ids.size
    val older = saved.ids.take(end).drop(shown)
    if (older.isEmpty()) return OlderRows(older, shown, held = 0)
    val mail = read(loginId, CacheKind.Email, older).keys
    val held = older.takeWhile { it in mail }.size
    return OlderRows(if (held == older.size) older else older.take(maxOf(held, page)), shown, held)
}

private const val FIRST_PAGES = 4
