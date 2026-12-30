package com.otusfoss.mail.feature.inbox.data

import com.otusfoss.mail.core.cache.MailCache
import com.otusfoss.mail.core.storage.decodedOrNull
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/** Another list on the device whose [listing] adds the rows it has in [mailboxIds]. */
internal class ListBeside(
    val listing: Listing,
    val mailboxIds: Set<String>,
)

/** The unfiltered list of each mailbox of [lists], by the key of the list it fills. */
internal suspend fun MailCache.folderLists(
    loginId: String,
    lists: List<ListingQuery>,
): Map<String, List<ListBeside>> =
    lists.associate { own ->
        own.key to
            own.mailboxIds.mapNotNull { id ->
                val folder = ListingQuery(setOf(id), mailFilter(listOf(id), emptyList()), own.sort, own.conversations)
                listings(loginId, listOf(folder)).values.firstOrNull()?.let { ListBeside(it, setOf(id)) }
            }
    }

/**
 * The other unfiltered lists on the device that can add rows to each of [lists], by its key: those
 * that share a mailbox with it and loaded after it, or all of them when it is [unanswered] by the
 * [saved] lists. An Inbox with the user's own folders is one list on the server, so a folder read only
 * with it has no list of its own, and a folder's own list can be older than what the Inbox loaded.
 * With [among], only lists with these keys count.
 */
internal suspend fun MailCache.listsBeside(
    loginId: String,
    lists: List<ListingQuery>,
    saved: Map<String, Listing>,
    unanswered: List<ListingQuery>,
    among: Set<String>? = null,
): Map<String, List<ListBeside>> {
    if (lists.isEmpty()) return emptyMap()
    val use = listingUse(loginId)
    return lists.associate { own ->
        val since = if (own in unanswered) 0 else use[own.key] ?: 0
        val order = own.key.removeSuffix(own.filter.toJson().toString())
        own.key to
            use
                .filter { (key, loaded) -> key != own.key && loaded >= since && (among == null || key in among) }
                .filterKeys { key -> unfilteredMailboxes(key, order).any { it in own.mailboxIds } }
                .keys
                .mapNotNull { value(loginId, it)?.decodedOrNull(Listing.serializer()) }
                .map { ListBeside(it.downTo(saved[own.key]), own.mailboxIds) }
    }
}

/**
 * This list down to the last row of [own]. While [own] has more, the merged rows end there, so the
 * device need not read the mail of the others.
 */
private fun Listing.downTo(own: Listing?): Listing {
    val last = own?.takeIf { it.hasMore }?.ids?.lastOrNull()
    return if (last in ids) copy(ids = ids.take(ids.indexOf(last) + 1)) else this
}

/** The mailboxes of the unfiltered list whose [key] starts with [order]; none for any other list. */
internal fun unfilteredMailboxes(
    key: String,
    order: String,
): Set<String> {
    val saved = key.takeIf { it.startsWith(order) }?.removePrefix(order)
    val filter = saved?.decodedOrNull(JsonObject.serializer()) ?: return emptySet()
    val conditions = filter["conditions"] as? JsonArray ?: listOf(filter)
    val mailboxes = conditions.mapNotNull { it.onlyMailbox }
    return if (mailboxes.size == conditions.size) mailboxes.toSet() else emptySet()
}

/** The mailbox this filter asks for, when it asks for nothing else. */
private val JsonElement.onlyMailbox: String?
    get() = jsonObject["inMailbox"]?.takeIf { jsonObject.size == 1 }?.jsonPrimitive?.content
