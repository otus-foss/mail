package com.otusfoss.mail.core.mail

import com.otusfoss.core.jmap.JmapFilter
import com.otusfoss.core.jmap.JmapSort
import com.otusfoss.core.jmap.anyOf
import com.otusfoss.core.jmap.filterCondition
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonPrimitive

/** `Email/query` order with the most recently received mail first (RFC 8621, section 4.4.2). */
internal val NEWEST_FIRST = listOf(JmapSort("receivedAt", isAscending = false))

/** The `Email/query` filter for the mail in mailbox [id] (RFC 8621, section 4.4.1). */
internal fun inMailbox(id: String): JmapFilter = filterCondition("inMailbox", JsonPrimitive(id))

/**
 * The `Email/query` filter for mail with a header lists and newsletters add (RFC 2919, RFC 2369);
 * `header` with only a name asks whether it is there (RFC 8621, section 4.4.1). Some servers, such
 * as Stalwart, find nothing by it.
 */
internal val FROM_A_LIST: JmapFilter =
    anyOf(listOf("List-Id", "List-Unsubscribe").map { filterCondition("header", JsonArray(listOf(JsonPrimitive(it)))) })
