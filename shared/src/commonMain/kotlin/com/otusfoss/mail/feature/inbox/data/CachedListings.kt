package com.otusfoss.mail.feature.inbox.data

import com.otusfoss.core.jmap.JmapException
import com.otusfoss.core.jmap.JmapFilter
import com.otusfoss.core.jmap.jmapDecoding
import com.otusfoss.core.jmap.login.JmapLogin
import com.otusfoss.mail.core.cache.MailCache
import com.otusfoss.mail.core.mailbox.MailFolder
import com.otusfoss.mail.core.mailbox.MailboxRole
import com.otusfoss.mail.core.messages.data.ListingPage
import com.otusfoss.mail.core.messages.data.ServerSites
import com.otusfoss.mail.core.messages.data.receivedAt
import com.otusfoss.mail.core.messages.domain.FilterSort
import com.otusfoss.mail.core.messages.domain.MailScope
import com.otusfoss.mail.core.messages.domain.TypeFacet
import com.otusfoss.mail.core.messages.domain.WaitingDraft
import com.otusfoss.mail.feature.inbox.domain.MailQuery
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.datetime.TimeZone
import kotlin.time.Instant

/**
 * The lists of [scope] among [mailboxes] that [query] keeps, with its [conditions]. Mail a filter
 * narrows, and an Inbox with the user's own folders, is one list across its mailboxes, so the server
 * sends one page of it instead of a page per folder. Otherwise each mailbox keeps the list its own
 * page shares.
 */
internal fun MailScope.listingQueries(
    mailboxes: List<MailFolder>,
    loginId: String,
    query: MailQuery,
    conditions: List<JmapFilter>,
): List<ListingQuery> =
    listedTogether(mailboxes, loginId, query, conditions).map { it.listing(conditions, query.filters.sort) }

/** The mailboxes of each list: those that show conversations apart from those that show emails. */
private fun MailScope.listedTogether(
    mailboxes: List<MailFolder>,
    loginId: String,
    query: MailQuery,
    conditions: List<JmapFilter>,
): List<List<MailFolder>> {
    val chosen = chosen(mailboxes, loginId, query)
    val narrowed = conditions.isNotEmpty() || query.filters.clientOnly
    val together = narrowed || (this is MailScope.Roles && ownFolders)
    return if (together) chosen.groupBy { it.listsConversations }.values.toList() else chosen.map { listOf(it) }
}

/** The Inbox this scope is without the user's own folders, or the usual one, with them. */
private fun MailScope.withOwnFolders() =
    MailScope.Roles((this as? MailScope.Roles)?.roles ?: listOf(MailboxRole.Inbox), ownFolders = true)

private fun List<MailFolder>.listing(
    conditions: List<JmapFilter>,
    sort: FilterSort,
): ListingQuery {
    val ids = map { it.id }
    return ListingQuery(ids.toSet(), mailFilter(ids, conditions), sort, conversations = first().listsConversations)
}

/** Whether this mailbox shows a row per conversation, not one per email. */
internal val MailFolder.listsConversations: Boolean
    get() = role?.listsConversations ?: true

/**
 * [login]'s lists of [scope] among its kept [mailboxes] as the cache holds them, one page per list,
 * mapped like loaded rows, trusting DMARC results only from [serverSite] (see [ServerSites]).
 * Without a saved list for [query], or with one the server ignored (see [ignoredByServer]), the
 * mailboxes show the rows of their unfiltered lists that the device can check against [query] at
 * [now], or nothing when it cannot. None show when the query reads none of the login's mail. A row
 * whose email has left the mailbox since, such as after a move, is left out. A row that no longer
 * reads leaves the login out. The Drafts list also shows the [waiting] drafts, which the server
 * does not have yet, in place of the copies they replace. [shown] cuts a saved list, by key, to the
 * rows that show. A [view] that shares rows adds those of [listsBeside].
 */
internal suspend fun MailCache.cachedPages(
    login: JmapLogin,
    mailboxes: List<MailFolder>,
    scope: MailScope,
    query: MailQuery,
    view: CachedView,
    waiting: List<WaitingDraft> = emptyList(),
    shown: (String, Listing) -> Listing = { _, listing -> listing },
): List<ListingPage<ListedRow>> {
    val (now, zone, serverSite) = view
    val conditions = emailConditions(query, login.id, now, zone) ?: return emptyList()
    val check = localCheck(query, login.id, now, zone)
    val groups = scope.listedTogether(mailboxes, login.id, query, conditions)
    val queries = groups.map { it.listing(conditions, query.filters.sort) }
    val saved = listings(login.id, queries).mapValues { (key, listing) -> shown(key, listing) }
    // Each read waits its turn with a running sync, so only what shows other lists' rows reads them.
    val unanswered = queries.filter { own -> saved[own.key]?.let(query::ignoredByServer) ?: true }
    val beside =
        if (check == null) {
            emptyMap()
        } else {
            val filled = if (conditions.isEmpty()) queries else unanswered
            val folders = if (view.sharesRows) emptyMap() else folderLists(login.id, unanswered)
            // With the setting off again, the list it left can be newer than a folder's own, or the only one.
            val left = scope.withOwnFolders().listingQueries(mailboxes, login.id, query, emptyList())
            val among = left.map { it.key }.toSet().takeUnless { view.sharesRows }
            listsBeside(login.id, filled, saved, unanswered, among)
                .mapValues { (key, lists) -> folders[key].orEmpty() + lists }
        }
    val rowIds = (saved.values + beside.values.flatten().map { it.listing }).flatMap { it.ids }.toSet()
    val held = heldMail(login.id, rowIds, queries.flatMap { it.mailboxIds }.toSet().takeIf { view.sharesRows })
    val thread = threadView(login, mailboxes, groups.flatten(), query)
    val drafts = waiting.takeIf { conditions.isEmpty() || check != null }.orEmpty()
    return try {
        // Mapping hundreds of rows with their threads is too much work for the UI thread that asks.
        withContext(Dispatchers.Default) {
            jmapDecoding {
                groups.zip(queries).flatMap { (group, own) ->
                    // A list left while it loads stops mapping its rows.
                    ensureActive()
                    val lists = group.map { ListedMailbox(login, it, scope.nameOf(it), thread, zone, serverSite) }
                    val listing = saved[own.key]
                    val pages =
                        listOfNotNull(listing?.let { held.page(it, lists) }) +
                            beside[own.key].orEmpty().map { other ->
                                val shown = lists.filter { it.mailbox.id in other.mailboxIds }
                                held.page(other.listing, shown, check, more = listing == null)
                            }
                    val ownDrafts = lists.firstOrNull { it.mailbox.role == MailboxRole.Drafts }
                    if (ownDrafts == null || drafts.isEmpty()) pages else pages.withWaiting(drafts, ownDrafts, check)
                }
            }
        }
    } catch (expected: JmapException.NotJmap) {
        emptyList()
    }
}

/**
 * Whether the server's [listing] for this query is an empty Newsletters list, which a server that
 * ignores `header` conditions (RFC 8621, section 4.4.1), such as Stalwart, always answers. Its
 * newsletters then come from the rows the device holds, as before the server answers, and the
 * list ends there.
 */
private fun MailQuery.ignoredByServer(listing: Listing): Boolean =
    TypeFacet.Newsletters in filters.types && listing.ids.isEmpty()

/** What the rows of every list are read with; each read makes its [CachedView] of it. */
internal class RowLook(
    val zone: () -> TimeZone,
    val sites: ServerSites,
    val sharesRows: () -> Boolean,
)

/**
 * When and where cached rows are read: [now] and [zone] decide what a date filter keeps and how
 * dates show, and DMARC results count only from [serverSite] (see [ServerSites]). With [sharesRows],
 * a list also shows the rows that others of its mailboxes loaded (see [listsBeside]).
 */
internal data class CachedView(
    val now: Instant,
    val zone: TimeZone,
    val serverSite: String,
    val sharesRows: Boolean = false,
)

/**
 * These pages without the rows of the copies the [waiting] drafts replace, and with those drafts as
 * a page of their own, so they also show before the [list] loads.
 */
private fun List<ListingPage<ListedRow>>.withWaiting(
    waiting: List<WaitingDraft>,
    list: ListedMailbox,
    check: ((ListedRow) -> Boolean)?,
): List<ListingPage<ListedRow>> {
    val replaced = waiting.mapNotNull { it.draft.emailId }.map { "${list.login.id}/$it" }.toSet()
    val own =
        waiting
            .filterNot { it.discarded }
            .mapNotNull { it.row(list) }
            .filter { check?.invoke(it) ?: true }
    val others = map { page -> ListingPage(page.rows.filter { it.message.id !in replaced }, page.hasMore) }
    return others + ListingPage(own, hasMore = false)
}
