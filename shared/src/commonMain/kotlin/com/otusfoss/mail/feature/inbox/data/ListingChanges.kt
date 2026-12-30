package com.otusfoss.mail.feature.inbox.data

import com.otusfoss.core.jmap.JmapConnection
import com.otusfoss.core.jmap.JmapResponse
import com.otusfoss.core.jmap.QueryChangesMethod
import com.otusfoss.core.jmap.QueryChangesResult
import com.otusfoss.mail.core.mail.EmailType
import com.otusfoss.mail.core.mail.unlessCannotFollow
import com.otusfoss.mail.core.mail.unlessRefused
import com.otusfoss.mail.core.messages.data.CallGroup
import com.otusfoss.mail.core.messages.data.sendAll
import kotlinx.serialization.json.JsonPrimitive

/**
 * Each list of [pages] brought up to date, as [refreshCalls] asks for them. Those whose changes it
 * could not follow load again with `Email/query`.
 */
internal suspend fun JmapConnection.refreshPages(
    accountId: String,
    pages: ListPages,
    minimum: Int,
): List<Listing> {
    val answers = sendAll(pages.refreshCalls(accountId, minimum))
    val open = pages.requests.filterIndexed { index, _ -> answers[index] == null }
    val loaded =
        open
            .zip(queryPages(accountId, open)) { page, listing ->
                page.query.key to listing.over(pages.saved[page.query.key], page.limit)
            }.toMap()
    return pages.requests.zip(answers) { page, answer -> answer ?: loaded.getValue(page.query.key) }
}

/**
 * One call per list. A saved listing with a query state follows the changes since:
 * `Email/queryChanges` (RFC 8620, section 5.6) up to its last row, spliced into its ids. The others
 * load with `Email/query`. An answer is null when the server refuses the call or has more changes than
 * [MAX_LIST_CHANGES], when the changes would leave fewer than [minimum] rows while the server has more,
 * or when a query is short of its page.
 */
internal fun ListPages.refreshCalls(
    accountId: String,
    minimum: Int,
): List<CallGroup<Listing?>> =
    requests.map { page ->
        // A list shorter than its page, from before a folder changed, loads again: changes would not lengthen it.
        val listing =
            saved[page.query.key]?.takeIf { it.queryState != null && it.ids.size >= if (it.hasMore) page.limit else 1 }
        if (listing == null) {
            queryGroup(accountId, page) { query ->
                unlessRefused(query)?.takeUnless { it.isShort(page.limit) }?.over(saved[page.query.key], page.limit)
            }
        } else {
            CallGroup(size = 1) {
                val changes = call(page.changesMethod(accountId, listing))
                return@CallGroup { response: JmapResponse ->
                    unlessCannotFollow { response[changes] }
                        ?.let(listing::followed)
                        ?.takeIf { it.ids.size >= minimum || !it.hasMore }
                }
            }
        }
    }

private fun PageRequest.changesMethod(
    accountId: String,
    listing: Listing,
) = QueryChangesMethod(
    EmailType,
    accountId,
    sinceQueryState = checkNotNull(listing.queryState),
    filter = query.filter,
    sort = receivedOrder(query.sort),
    maxChanges = MAX_LIST_CHANGES,
    extra =
        mapOf(
            query.collapse,
            "calculateTotal" to JsonPrimitive(true),
            "upToId" to JsonPrimitive(listing.ids.last()),
        ),
)

/**
 * The listing after [changes]: removed ids leave, then each added id goes in at its index, lowest
 * first. An id added past the rows loaded so far waits for the next page. Null when [changes] name as
 * many ids as asked for: Stalwart then sends the oldest ones, without the newest mail or an error.
 */
private fun Listing.followed(changes: QueryChangesResult): Listing? {
    val changed = changes.removed.toSet() + changes.added.map { it.id }
    if (changed.size >= MAX_LIST_CHANGES) return null
    val kept = ids - changes.removed.toSet()
    val spliced =
        changes.added.fold(kept) { rows, added ->
            val index = added.index.toInt()
            if (added.index > rows.size) rows else rows.take(index) + added.id + rows.drop(index)
        }
    return Listing(
        spliced.distinct(),
        hasMore = changes.total?.let { spliced.size < it } ?: hasMore,
        queryState = changes.newQueryState,
    )
}

/** More list changes than this cost more to read than the list itself. */
private const val MAX_LIST_CHANGES = 250
