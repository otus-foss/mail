package com.otusfoss.mail.feature.subscriptions.data

import com.otusfoss.core.jmap.GetResult
import com.otusfoss.core.jmap.JmapCall
import com.otusfoss.core.jmap.JmapFilter
import com.otusfoss.core.jmap.QueryMethod
import com.otusfoss.core.jmap.QueryResult
import com.otusfoss.core.jmap.allOf
import com.otusfoss.core.jmap.filterCondition
import com.otusfoss.core.jmap.getFound
import com.otusfoss.core.json.types.toUtcDateSeconds
import com.otusfoss.mail.core.mail.EmailObject
import com.otusfoss.mail.core.mail.EmailType
import com.otusfoss.mail.core.mail.FROM_A_LIST
import com.otusfoss.mail.core.mail.MailAccount
import com.otusfoss.mail.core.mail.NEWEST_FIRST
import com.otusfoss.mail.core.mail.unlessRefused
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonPrimitive
import kotlin.time.Instant

/**
 * One account's mail since [since], newest first, a page at a time, without what is only in [bins].
 * It asks for the mail with a list header. A server that ignores or refuses `header` conditions
 * (RFC 8621, section 4.4.1), such as Stalwart, finds none, so then every mail is read and the
 * caller picks out the newsletters. Either way it reads at most [MAX_PAGES] pages.
 */
internal class NewsletterScan(
    private val account: MailAccount,
    private val bins: Set<String>,
    private val since: Instant,
) {
    private val limit = minOf(PAGE, account.session.getBatch)

    /** Gives [onPage] each page's emails and whether more follow. */
    suspend fun read(onPage: suspend (emails: List<EmailObject>, more: Boolean) -> Unit) {
        val listed = unlessRefused { page(FROM_A_LIST, position = 0) }?.takeIf { it.count > 0 }
        val conditions = FROM_A_LIST.takeIf { listed != null }
        var page = listed ?: page(conditions, position = 0)
        var position = 0
        repeat(MAX_PAGES) { index ->
            position += page.count
            val more = page.full && index < MAX_PAGES - 1
            onPage(page.emails, more)
            if (!more) return
            page = page(conditions, position)
        }
    }

    private suspend fun page(
        conditions: JmapFilter?,
        position: Int,
    ): Page {
        lateinit var query: JmapCall<QueryResult>
        lateinit var emails: JmapCall<GetResult<EmailObject>>
        val extra = mapOf("position" to JsonPrimitive(position))
        val response =
            account.connection.send {
                query = call(QueryMethod(EmailType, account.id, filter(conditions), NEWEST_FIRST, limit, extra))
                emails = getFound(query, EmailType, NEWSLETTER_PROPERTIES)
            }
        val found = response[query]
        // A server may cut a page shorter than asked, and then names the limit it applied.
        val full = found.ids.isNotEmpty() && found.ids.size >= (found.limit ?: limit.toLong())
        return Page(response[emails].list, found.ids.size, full)
    }

    private fun filter(conditions: JmapFilter?): JmapFilter =
        allOf(
            listOfNotNull(
                filterCondition("after", JsonPrimitive(since.toUtcDateSeconds())),
                bins
                    .takeIf { it.isNotEmpty() }
                    ?.let { filterCondition("inMailboxOtherThan", JsonArray(it.map(::JsonPrimitive))) },
                conditions,
            ),
        )

    private class Page(
        val emails: List<EmailObject>,
        val count: Int,
        val full: Boolean,
    )

    private companion object {
        const val PAGE = 100
        const val MAX_PAGES = 20
    }
}
