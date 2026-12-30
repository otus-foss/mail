package com.otusfoss.mail.feature.inbox.data

import com.otusfoss.core.jmap.JmapFilter
import com.otusfoss.core.jmap.anyOf
import com.otusfoss.core.jmap.filterCondition
import com.otusfoss.core.json.types.toUtcDateSeconds
import com.otusfoss.mail.feature.inbox.domain.InboxSearch
import com.otusfoss.mail.feature.inbox.domain.SearchField
import com.otusfoss.mail.feature.inbox.domain.isPhrase
import com.otusfoss.mail.feature.inbox.domain.terms
import kotlinx.datetime.DatePeriod
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atStartOfDayIn
import kotlinx.datetime.plus
import kotlinx.serialization.json.JsonPrimitive

/**
 * The `Email/query` conditions (RFC 8621, section 4.4.1) of what this search asks, all of which must
 * hold. Each term is a condition of its own, so terms can match different fields, as they do on the
 * device. A phrase goes in quotes, which ask the server for its words together. The search's
 * mailboxes and accounts are the scope's, left to the caller.
 */
internal fun InboxSearch.conditions(zone: TimeZone): List<JmapFilter> =
    buildList {
        terms.mapTo(this) { filterCondition(field.jmapName, JsonPrimitive(it.asSearchText())) }
        if (senders.isNotEmpty()) add(anyOf(senders.sorted().map { filterCondition("from", JsonPrimitive(it)) }))
        if (withFiles) add(filterCondition("hasAttachment", JsonPrimitive(true)))
        dateStart?.let { add(dayStart("after", LocalDate.parse(it), zone)) }
        dateEnd?.let { add(dayStart("before", LocalDate.parse(it).plus(DatePeriod(days = 1)), zone)) }
    }

/** The term as the server reads it: a phrase quoted, with the quotes and backslashes in it escaped. */
private fun String.asSearchText(): String = if (isPhrase) "\"" + replace(ESCAPED) { "\\" + it.value } + "\"" else this

private val ESCAPED = Regex("""["'\\]""")

/** The field's condition; `text` looks in the addresses, the subject, and the body. */
private val SearchField.jmapName: String
    get() =
        when (this) {
            SearchField.Anywhere -> "text"
            SearchField.Subject -> "subject"
            SearchField.Body -> "body"
        }

private fun dayStart(
    condition: String,
    day: LocalDate,
    zone: TimeZone,
): JmapFilter = filterCondition(condition, JsonPrimitive(day.atStartOfDayIn(zone).toUtcDateSeconds()))
