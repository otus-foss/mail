package com.otusfoss.mail.core.dates.data

import com.otusfoss.core.jmap.GetResult
import com.otusfoss.core.jmap.JmapCall
import com.otusfoss.core.jmap.JmapFilter
import com.otusfoss.core.jmap.QueryMethod
import com.otusfoss.core.jmap.QueryResult
import com.otusfoss.core.json.types.toUtcDateSeconds
import com.otusfoss.mail.core.mail.EmailObject
import com.otusfoss.mail.core.mail.EmailType
import com.otusfoss.mail.core.mail.MailAccount
import com.otusfoss.mail.core.mail.NEWEST_FIRST
import com.otusfoss.mail.core.mailbox.MailFolder
import com.otusfoss.mail.core.messages.data.CreatedMail
import com.otusfoss.mail.core.messages.data.emailStateNow
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlin.time.Clock
import kotlin.time.Duration.Companion.days
import kotlin.time.Instant

/** The most mails one look back reads, newest first. */
internal const val MAX_AHEAD_MAILS = 500

/** How far the first pass, and a look back after a forgotten state, go. */
private val LOOK_BACK = 180.days

/** The oldest arrival of a mail that is still read ahead. */
internal fun Clock.lookBackStart(): Instant = now() - LOOK_BACK

/**
 * The ids of the newest [MAX_AHEAD_MAILS] mails received since [after] that are in a folder whose
 * dates count, with the `Email` state from before they were listed (RFC 8621, section 4.4), so
 * that mail arriving meanwhile shows as created after it. [beforePage] runs before each page is
 * asked for, and can end the listing by throwing.
 */
internal suspend fun MailAccount.receivedSince(
    after: Instant,
    folders: List<MailFolder>,
    beforePage: () -> Unit,
): CreatedMail {
    val filter = receivedFilter(after, folders.filter { it.role?.staysQuiet == true }.map { it.id })

    fun query(position: Int) =
        QueryMethod(
            EmailType,
            id,
            filter,
            NEWEST_FIRST,
            MAX_AHEAD_MAILS - position,
            mapOf("position" to JsonPrimitive(position)),
        )
    lateinit var now: JmapCall<GetResult<EmailObject>>
    lateinit var first: JmapCall<QueryResult>
    beforePage()
    val response =
        connection.send {
            now = call(emailStateNow(id))
            first = call(query(0))
        }
    var page = response[first]
    var ids = page.ids
    // A server that caps a page names its limit, and the rest is asked for by position.
    while (page.limit != null && page.ids.isNotEmpty() && ids.size < MAX_AHEAD_MAILS) {
        beforePage()
        page = connection.call(query(ids.size))
        ids = ids + page.ids
    }
    return CreatedMail(response[now].state, ids.distinct().take(MAX_AHEAD_MAILS))
}

private fun receivedFilter(
    after: Instant,
    quiet: List<String>,
): JmapFilter =
    JmapFilter.Condition(
        buildJsonObject {
            put("after", JsonPrimitive(after.toUtcDateSeconds()))
            if (quiet.isNotEmpty()) put("inMailboxOtherThan", JsonArray(quiet.map(::JsonPrimitive)))
        },
    )
