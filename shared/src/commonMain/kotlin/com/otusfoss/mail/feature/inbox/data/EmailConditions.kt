package com.otusfoss.mail.feature.inbox.data

import com.otusfoss.core.jmap.JmapFilter
import com.otusfoss.core.jmap.JmapSort
import com.otusfoss.core.jmap.allOf
import com.otusfoss.core.jmap.anyOf
import com.otusfoss.core.jmap.filterCondition
import com.otusfoss.core.json.types.toUtcDateSeconds
import com.otusfoss.mail.core.mail.Keywords
import com.otusfoss.mail.core.mail.inMailbox
import com.otusfoss.mail.core.messages.data.receivedAt
import com.otusfoss.mail.core.messages.domain.FilterSort
import com.otusfoss.mail.core.messages.domain.QuickFacet
import com.otusfoss.mail.core.messages.domain.ReadStatus
import com.otusfoss.mail.core.messages.domain.RecipientField
import com.otusfoss.mail.core.messages.domain.TypeFacet
import com.otusfoss.mail.feature.inbox.domain.InboxFilters
import com.otusfoss.mail.feature.inbox.domain.MailQuery
import com.otusfoss.mail.feature.inbox.domain.bounds
import kotlinx.datetime.TimeZone
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonPrimitive
import kotlin.time.Instant

/**
 * The `Email/query` conditions (RFC 8621, section 4.4.1) [query] puts on the mail of [loginId],
 * all of which must hold; null when the query reads none of that login's mail. Mailboxes are left
 * to the caller. Needs my reply, Awaiting reply, Conversations, and Calendar invites have no
 * condition; the caller checks them on the loaded threads.
 */
internal fun emailConditions(
    query: MailQuery,
    loginId: String,
    now: Instant,
    zone: TimeZone,
): List<JmapFilter>? {
    if (!query.reads(loginId)) return null
    val filters = query.filters
    val dates = filters.date.bounds(now, zone)
    return buildList {
        val status = filters.status.condition()
        if (status != null) add(status)
        filters.quick.sortedBy { it.ordinal }.mapNotNullTo(this) { it.condition(query, loginId) }
        if (TypeFacet.Newsletters in filters.types) add(anyOf(LIST_HEADERS.map { header(it) }))
        val from = filters.fromAddresses
        if (from.isNotEmpty()) add(anyOf(from.sorted().map { filterCondition("from", JsonPrimitive(it)) }))
        val recipient = recipientCondition(query, loginId)
        if (recipient != null) add(recipient)
        val after = dates.after
        if (after != null) add(filterCondition("after", JsonPrimitive(after.toUtcDateSeconds())))
        val before = dates.before
        if (before != null) add(filterCondition("before", JsonPrimitive(before.toUtcDateSeconds())))
        val minBytes = filters.size.minBytes
        if (minBytes != null) add(filterCondition("minSize", JsonPrimitive(minBytes)))
    }
}

private fun ReadStatus.condition(): JmapFilter? =
    when (this) {
        ReadStatus.All -> null
        ReadStatus.Unread -> keyword("notKeyword", Keywords.SEEN)
        ReadStatus.Read -> keyword("hasKeyword", Keywords.SEEN)
    }

/** This choice's condition for [loginId]; null for the choices the caller checks on loaded threads. */
private fun QuickFacet.condition(
    query: MailQuery,
    loginId: String,
): JmapFilter? =
    when (this) {
        QuickFacet.Flagged -> keyword("hasKeyword", Keywords.FLAGGED)
        QuickFacet.ReadLater -> inMailbox(query.readLaterIds.getValue(loginId))
        QuickFacet.Attachments -> filterCondition("hasAttachment", JsonPrimitive(true))
        QuickFacet.Forwarded -> keyword("hasKeyword", Keywords.FORWARDED)
        QuickFacet.NeedsMyReply, QuickFacet.AwaitingReply, QuickFacet.Conversations -> null
    }

/** Mail to the [recipientAddresses] in the [recipientFields]; null when no recipient is chosen. */
private fun recipientCondition(
    query: MailQuery,
    loginId: String,
): JmapFilter? {
    val addresses = recipientAddresses(query, loginId) ?: return null
    val fields = query.filters.recipientFields.sortedBy { it.ordinal }
    return anyOf(addresses.flatMap { address -> fields.map { filterCondition(it.jmapName, JsonPrimitive(address)) } })
}

/**
 * The recipients [query] asks for in [loginId]'s mail: the login's own chosen addresses and every
 * other chosen recipient. When only the fields differ from the default, the login's own
 * addresses stand for the recipients. Null when neither is chosen.
 */
internal fun recipientAddresses(
    query: MailQuery,
    loginId: String,
): List<String>? {
    val filters = query.filters
    val chosen = filters.sentTo.filter { it.accountId == loginId }.map { it.address } + filters.to.sorted()
    val ownAddresses = filters.sentTo.isEmpty() && filters.receivedIn != RecipientField.Default
    return when {
        chosen.isNotEmpty() -> chosen
        ownAddresses -> query.addresses[loginId].orEmpty().toList()
        else -> null
    }
}

/** The fields recipients are looked up in; no field chosen reads as all. */
internal val InboxFilters.recipientFields: Set<RecipientField>
    get() = receivedIn.ifEmpty { RecipientField.entries.toSet() }

/** The mail in any of [mailboxIds] that meets every one of [conditions]. */
internal fun mailFilter(
    mailboxIds: Collection<String>,
    conditions: List<JmapFilter>,
): JmapFilter {
    val inMailboxes = anyOf(mailboxIds.map(::inMailbox))
    return if (conditions.isEmpty()) inMailboxes else allOf(listOf(inMailboxes) + conditions)
}

/** `Email/query` order by arrival for [sort]. */
internal fun receivedOrder(sort: FilterSort): List<JmapSort> =
    listOf(JmapSort("receivedAt", isAscending = sort == FilterSort.OldestFirst))

/** Whether the email has [name] at all: `header` with only a name (RFC 8621, section 4.4.1). */
private fun header(name: String): JmapFilter = filterCondition("header", JsonArray(listOf(JsonPrimitive(name))))

private fun keyword(
    name: String,
    keyword: String,
): JmapFilter = filterCondition(name, JsonPrimitive(keyword))

/** Headers lists and newsletters add (RFC 2919, RFC 2369); `header` with only a name asks whether it is there. */
private val LIST_HEADERS = listOf("List-Id", "List-Unsubscribe")
