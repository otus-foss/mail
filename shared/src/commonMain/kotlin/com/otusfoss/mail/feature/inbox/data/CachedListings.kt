package com.otusfoss.mail.feature.inbox.data

import com.otusfoss.core.jmap.JmapException
import com.otusfoss.core.jmap.JmapFilter
import com.otusfoss.core.jmap.jmapDecoding
import com.otusfoss.core.jmap.login.JmapLogin
import com.otusfoss.mail.core.cache.CacheKind
import com.otusfoss.mail.core.cache.MailCache
import com.otusfoss.mail.core.mail.EmailObject
import com.otusfoss.mail.core.mail.ThreadObject
import com.otusfoss.mail.core.mail.objects
import com.otusfoss.mail.core.mail.receivedTime
import com.otusfoss.mail.core.mailbox.MailFolder
import com.otusfoss.mail.core.mailbox.MailboxRole
import com.otusfoss.mail.core.messages.data.ListingPage
import com.otusfoss.mail.core.messages.data.ServerSites
import com.otusfoss.mail.core.messages.data.ThreadView
import com.otusfoss.mail.core.messages.data.boxes
import com.otusfoss.mail.core.messages.data.inConversation
import com.otusfoss.mail.core.messages.data.memberIds
import com.otusfoss.mail.core.messages.data.receivedAt
import com.otusfoss.mail.core.messages.data.toMessage
import com.otusfoss.mail.core.messages.domain.FilterSort
import com.otusfoss.mail.core.messages.domain.MailLocation
import com.otusfoss.mail.core.messages.domain.MailMessage
import com.otusfoss.mail.core.messages.domain.MailScope
import com.otusfoss.mail.core.messages.domain.TypeFacet
import com.otusfoss.mail.core.messages.domain.WaitingDraft
import com.otusfoss.mail.feature.inbox.domain.MailQuery
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.datetime.TimeZone
import kotlin.time.Instant

/** The list of each mailbox of [scope] among [mailboxes] that [query] keeps, with its [conditions]. */
internal fun MailScope.listingQueries(
    mailboxes: List<MailFolder>,
    loginId: String,
    query: MailQuery,
    conditions: List<JmapFilter>,
): List<ListingQuery> =
    chosen(mailboxes, loginId, query).map { mailbox ->
        mailbox.listing(mailFilter(listOf(mailbox.id), conditions), query.filters.sort)
    }

private fun MailFolder.listing(
    filter: JmapFilter,
    sort: FilterSort,
) = ListingQuery(id, filter, sort, conversations = role?.listsConversations ?: true)

/**
 * [login]'s lists of [scope] among its kept [mailboxes] as the cache holds them, one page per
 * mailbox, mapped like loaded rows, trusting DMARC results only from [serverSite] (see
 * [ServerSites]). A mailbox without a saved list for [query], or whose list the server ignored
 * (see [ignoredByServer]), shows the rows of its unfiltered list that the device can check against
 * [query] at [now], or nothing when it cannot. None show when
 * the query reads none of the login's mail. A row whose email has left the mailbox since, such
 * as after a move, is left out. A row that no longer reads leaves the login out. The Drafts list
 * also shows the [waiting] drafts, which the server does not have yet, in place of the copies
 * they replace.
 */
internal suspend fun MailCache.cachedPages(
    login: JmapLogin,
    mailboxes: List<MailFolder>,
    scope: MailScope,
    query: MailQuery,
    view: CachedView,
    waiting: List<WaitingDraft> = emptyList(),
): List<ListingPage<ListedRow>> {
    val (now, zone, serverSite) = view
    val conditions = emailConditions(query, login.id, now, zone) ?: return emptyList()
    val check = localCheck(query, login.id, now, zone)
    val chosen = scope.chosen(mailboxes, login.id, query)
    val queries = scope.listingQueries(mailboxes, login.id, query, conditions)
    val unfiltered = chosen.map { it.listing(mailFilter(listOf(it.id), emptyList()), query.filters.sort) }
    val saved = listings(login.id, queries)
    val unanswered = queries.map { saved[it.key]?.let { listing -> query.ignoredByServer(listing) } ?: true }
    // Each read waits its turn with a running sync, so only mailboxes without a list of their own
    // read the unfiltered one.
    val missing = unfiltered.filterIndexed { index, _ -> check != null && unanswered[index] }
    val listings = saved + listings(login.id, missing)
    val held = heldMail(login.id, listings.values.flatMap { it.ids }.toSet())
    val view =
        ThreadView(
            shown = chosen.map { it.id }.toSet(),
            trashAndJunk = mailboxes.filter { it.isBin }.map { it.id }.toSet(),
            sent = mailboxes.filter { it.role == MailboxRole.Sent }.map { it.id }.toSet(),
            own = query.addresses[login.id].orEmpty() + login.username,
        )
    return try {
        // Mapping hundreds of rows with their threads is too much work for the UI thread that asks.
        withContext(Dispatchers.Default) {
            jmapDecoding {
                chosen.indices.mapNotNull { index ->
                    // A list left while it loads stops mapping its rows.
                    ensureActive()
                    val list = ListedMailbox(login, chosen[index], scope.nameOf(chosen[index]), view, zone, serverSite)
                    val local = listings[unfiltered[index].key]?.takeIf { check != null && unanswered[index] }
                    val shown = MailboxListings(listings[queries[index].key], local)
                    held.shownPage(list, shown, query, check, waiting.takeIf { conditions.isEmpty() || check != null })
                }
            }
        }
    } catch (expected: JmapException.NotJmap) {
        emptyList()
    }
}

/**
 * A mailbox's saved list for the query, and its unfiltered list when the device narrows that one
 * instead, as before the server answers or where it ignores the query.
 */
private class MailboxListings(
    val filtered: Listing?,
    val local: Listing?,
)

/**
 * The page [list] shows from [shown]: the unfiltered list narrowed by [check] where the device
 * narrows it, or else the query's own list. A Drafts list adds the [waiting] drafts, given only
 * where the device can check them.
 */
private fun HeldMail.shownPage(
    list: ListedMailbox,
    shown: MailboxListings,
    query: MailQuery,
    check: ((ListedRow) -> Boolean)?,
    waiting: List<WaitingDraft>?,
): ListingPage<ListedRow>? {
    val page =
        when {
            shown.local != null -> page(shown.local, list, check, more = shown.filtered == null)
            shown.filtered != null -> page(shown.filtered, list)
            else -> null
        }
    val ownDrafts = waiting.takeIf { list.mailbox.role == MailboxRole.Drafts }
    return if (ownDrafts.isNullOrEmpty()) page else withWaiting(page, ownDrafts, list, check, query.filters.sort)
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

/** A list row, with when its email arrived, which orders rows across lists. */
internal class ListedRow(
    val message: MailMessage,
    val receivedAt: Instant,
    /** Whether a mailing list or newsletter sent it, from its list headers. */
    val fromList: Boolean = false,
)

/** The mailbox a list shows, and what its rows are mapped with. */
private class ListedMailbox(
    val login: JmapLogin,
    val mailbox: MailFolder,
    val name: String,
    val view: ThreadView,
    val zone: TimeZone,
    val serverSite: String,
)

/** The cached row emails of some lists, their threads, and those threads' emails. */
private class HeldMail(
    val rows: Map<String, EmailObject>,
    val threads: Map<String, ThreadObject>,
    val members: Map<String, EmailObject>,
) {
    /** [listing]'s rows that pass [check]; it has more when it does and [more] allows. */
    fun page(
        listing: Listing,
        list: ListedMailbox,
        check: ((ListedRow) -> Boolean)? = null,
        more: Boolean = true,
    ): ListingPage<ListedRow> =
        ListingPage(
            listing.ids
                .mapNotNull { row(it, list) }
                .filter { check?.invoke(it) ?: true },
            listing.hasMore && more,
        )

    fun row(
        id: String,
        list: ListedMailbox,
    ): ListedRow? {
        val row = rows[id]?.takeIf { list.mailbox.id in it.boxes } ?: return null
        // A list of emails, not conversations, shows each row as its own email.
        val thread =
            if (list.mailbox.role?.listsConversations == false) {
                emptyList()
            } else {
                threads[row.threadId]?.emailIds.orEmpty().mapNotNull { members[it] }
            }
        val login = list.login
        val message =
            row
                .toMessage(
                    MailLocation(
                        list.name,
                        login.name,
                        login.id,
                        login.username,
                        mailboxId = list.mailbox.id,
                        mailboxRole = list.mailbox.role,
                    ),
                    list.zone,
                    list.serverSite,
                ).inConversation(row, thread, list.mailbox.id, list.view, list.zone)
        return ListedRow(message, row.receivedTime, row.fromList)
    }
}

/**
 * [page] with the rows of the [waiting] drafts, each where its save time puts it in [sort] order,
 * and without the rows of the copies they replace. A list that has not loaded yet shows them alone.
 */
private fun HeldMail.withWaiting(
    page: ListingPage<ListedRow>?,
    waiting: List<WaitingDraft>,
    list: ListedMailbox,
    check: ((ListedRow) -> Boolean)?,
    sort: FilterSort,
): ListingPage<ListedRow> {
    val replaced = waiting.mapNotNull { it.draft.emailId }.map { "${list.login.id}/$it" }.toSet()
    val own =
        waiting
            .filterNot { it.discarded }
            .map { HeldMail(mapOf(it.id to it.toEmail(list.mailbox.id)), emptyMap(), emptyMap()).row(it.id, list) }
            .filterNotNull()
            .filter { check?.invoke(it) ?: true }
    val rows = page?.rows.orEmpty().filter { it.message.id !in replaced } + own
    val oldestFirst = rows.sortedBy { it.receivedAt }
    val ordered = if (sort == FilterSort.OldestFirst) oldestFirst else oldestFirst.reversed()
    return ListingPage(ordered, page?.hasMore ?: false)
}

/** Thread emails come from the member objects, or from row objects for emails that are rows too. */
private suspend fun MailCache.heldMail(
    loginId: String,
    rowIds: Set<String>,
): HeldMail {
    val rows = objects(loginId, CacheKind.Email, EmailObject.serializer(), rowIds)
    val threadIds =
        rows.values
            .map { it.threadId }
            .filter { it.isNotEmpty() }
            .toSet()
    val threads = objects(loginId, CacheKind.Thread, ThreadObject.serializer(), threadIds)
    val memberIds = threads.values.flatMap { it.emailIds }.toSet()
    val members = objects(loginId, CacheKind.Member, EmailObject.serializer(), memberIds)
    val rowMembers = objects(loginId, CacheKind.Email, EmailObject.serializer(), memberIds - members.keys)
    return HeldMail(rows, threads, rowMembers + members)
}
