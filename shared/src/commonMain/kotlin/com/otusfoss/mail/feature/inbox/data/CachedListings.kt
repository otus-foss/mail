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
 * narrows is one list across its mailboxes, so the server sends one page of it instead of a page
 * per folder. Without one each mailbox keeps the list its own page shares.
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
    return if (narrowed) chosen.groupBy { it.listsConversations }.values.toList() else chosen.map { listOf(it) }
}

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
 * rows that show.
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
    // Each read waits its turn with a running sync, so only mailboxes without a list of their own
    // read the unfiltered one.
    val unanswered =
        groups
            .filterIndexed { index, _ -> saved[queries[index].key]?.let(query::ignoredByServer) ?: true }
            .takeIf { check != null }
            .orEmpty()
            .flatten()
            .associateWith { listOf(it).listing(emptyList(), query.filters.sort) }
    val unfiltered = listings(login.id, unanswered.values.toList())
    // Apps from before one list ran across mailboxes kept one per mailbox; they show until it loads.
    val apart =
        groups
            .filterIndexed { index, group -> group.size > 1 && saved[queries[index].key] == null }
            .flatten()
            .associateWith { listOf(it).listing(conditions, query.filters.sort) }
    val own = listings(login.id, apart.values.toList()).filterValues { !query.ignoredByServer(it) }
    val held = heldMail(login.id, (saved + unfiltered + own).values.flatMap { it.ids }.toSet())
    val thread = threadView(login, mailboxes, groups.flatten(), query)
    val drafts = waiting.takeIf { conditions.isEmpty() || check != null }.orEmpty()
    return try {
        // Mapping hundreds of rows with their threads is too much work for the UI thread that asks.
        withContext(Dispatchers.Default) {
            jmapDecoding {
                groups.zip(queries).flatMap { (group, together) ->
                    // A list left while it loads stops mapping its rows.
                    ensureActive()
                    val lists = group.map { ListedMailbox(login, it, scope.nameOf(it), thread, zone, serverSite) }
                    val listing = saved[together.key]
                    val pages =
                        lists
                            .mapNotNull { list ->
                                own[apart[list.mailbox]?.key]?.let { return@mapNotNull held.page(it, listOf(list)) }
                                val local = unfiltered[unanswered[list.mailbox]?.key] ?: return@mapNotNull null
                                held.page(local, listOf(list), check, more = listing == null)
                            }.ifEmpty { listOfNotNull(listing?.let { held.page(it, lists) }) }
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

/**
 * When and where cached rows are read: [now] and [zone] decide what a date filter keeps and how
 * dates show, and DMARC results count only from [serverSite] (see [ServerSites]).
 */
internal data class CachedView(
    val now: Instant,
    val zone: TimeZone,
    val serverSite: String,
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
