package com.otusfoss.mail.feature.subscriptions.data

import com.otusfoss.core.jmap.ChangesMethod
import com.otusfoss.core.jmap.ChangesResult
import com.otusfoss.core.jmap.GetMethod
import com.otusfoss.core.jmap.GetResult
import com.otusfoss.core.jmap.JmapCall
import com.otusfoss.core.jmap.JmapFilter
import com.otusfoss.core.jmap.JmapIds
import com.otusfoss.core.jmap.QueryMethod
import com.otusfoss.core.jmap.QueryResult
import com.otusfoss.core.jmap.allOf
import com.otusfoss.core.jmap.anyOf
import com.otusfoss.core.jmap.filterCondition
import com.otusfoss.core.jmap.getFound
import com.otusfoss.core.json.types.toUtcDateSeconds
import com.otusfoss.mail.core.mail.EmailObject
import com.otusfoss.mail.core.mail.EmailType
import com.otusfoss.mail.core.mail.FROM_A_LIST
import com.otusfoss.mail.core.mail.MailAccount
import com.otusfoss.mail.core.mail.NEWEST_FIRST
import com.otusfoss.mail.core.mail.inMailbox
import com.otusfoss.mail.core.mail.unlessRefused
import com.otusfoss.mail.core.messages.data.boxes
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
    private val most = limit * MAX_PAGES

    /**
     * Gives [onPage] each page's emails and whether more follow. Returns the `Email` state the
     * first page matched.
     */
    suspend fun read(onPage: suspend (emails: List<EmailObject>, more: Boolean) -> Unit): String {
        val listed = unlessRefused { page(FROM_A_LIST, position = 0) }?.takeIf { it.count > 0 }
        val conditions = FROM_A_LIST.takeIf { listed != null }
        var page = listed ?: page(conditions, position = 0)
        val state = page.state
        var position = 0
        repeat(MAX_PAGES) { index ->
            position += page.count
            val more = page.full && index < MAX_PAGES - 1
            onPage(page.emails, more)
            if (!more) return state
            page = page(conditions, position)
        }
        return state
    }

    /**
     * What [read] would find, asking only for ids and for the emails that [last] did not read.
     * Null when [last] fits in one page, which [read] gets in no more requests, or when its ids may
     * name other mail by now, such as after the server was set up again: the server no longer knows
     * its state, or gives one of its emails another date. Also null when the server gives no full
     * list of ids.
     */
    suspend fun readNew(last: LastScan): LastScan? {
        if (last.received.size <= limit) return null
        lateinit var changes: JmapCall<ChangesResult>
        lateinit var sample: JmapCall<GetResult<EmailObject>>
        lateinit var query: JmapCall<QueryResult>
        var binned: JmapCall<QueryResult>? = null
        val response =
            account.connection.send {
                changes = call(ChangesMethod(EmailType, account.id, last.state, maxChanges = 1))
                sample = call(GetMethod(EmailType, account.id, JmapIds.Of(last.sampleIds()), SAMPLE_PROPERTIES))
                query = call(idQuery(FROM_A_LIST, position = 0))
                if (bins.isNotEmpty()) binned = call(idQuery(anyOf(bins.map(::inMailbox)), position = 0))
            }
        val state =
            unlessRefused {
                response[changes]
                response[sample]
            }?.takeIf { last.names(it.list) }?.state
        val alsoInBins =
            unlessRefused {
                binned
                    ?.let { response[it] }
                    ?.ids
                    .orEmpty()
                    .toSet()
            }
        val listed = unlessRefused { response[query] }?.takeIf { it.ids.isNotEmpty() }
        val conditions = FROM_A_LIST.takeIf { listed != null }
        val ids = state?.let { unlessRefused { ids(conditions, listed ?: idPage(conditions, position = 0)) } }
        return ids?.let { last.updated(state, it, alsoInBins.orEmpty()) }
    }

    /**
     * The ids of all pages from the [first] on, up to as many pages as [read] takes. The server's
     * total also tells of a page it cut without naming the limit; without a total, only an empty
     * page is the end. Null when the ids end before the total.
     */
    private suspend fun ids(
        conditions: JmapFilter?,
        first: QueryResult,
    ): List<String>? {
        val ids = first.ids.toMutableList()
        var page = first
        repeat(MAX_PAGES - 1) {
            val end = minOf(page.total ?: Long.MAX_VALUE, most.toLong())
            if (page.ids.isNotEmpty() && ids.size < end) {
                page = idPage(conditions, ids.size)
                ids += page.ids
            }
        }
        val endedEarly = page.ids.isEmpty() && ids.size < (page.total ?: 0)
        return ids.takeUnless { endedEarly }
    }

    /**
     * This scan with the mail of [ids], of which it reads what it does not hold. [alsoInBins] is in
     * [bins] beside its other folders. A newsletter that got or left a bin since is read again,
     * since [JmapSubscriptions.cached] hides one by the folders it is kept with.
     */
    private suspend fun LastScan.updated(
        state: String,
        ids: List<String>,
        alsoInBins: Set<String>,
    ): LastScan {
        val held = newsletters.filter { (id, email) -> email.boxes.any { it in bins } == (id in alsoInBins) }
        val read =
            ids
                .filter { it !in held && it !in others }
                .chunked(limit)
                .map { GetMethod(EmailType, account.id, JmapIds.Of(it), NEWSLETTER_PROPERTIES) }
                .flatMap { account.connection.call(it).list }
                .associateBy { it.id }
        return LastScan(
            state = state,
            newsletters = ids.mapNotNull { held[it] ?: read[it]?.takeIf(EmailObject::fromList) }.associateBy { it.id },
            others =
                ids
                    .mapNotNull { id ->
                        val received = others[id] ?: read[id]?.takeUnless(EmailObject::fromList)?.receivedAt
                        received?.let { id to it }
                    }.toMap(),
        )
    }

    private suspend fun idPage(
        conditions: JmapFilter?,
        position: Int,
    ): QueryResult = account.connection.call(idQuery(conditions, position))

    private fun idQuery(
        conditions: JmapFilter?,
        position: Int,
    ) = query(conditions, position, most - position, mapOf("calculateTotal" to JsonPrimitive(true)))

    private fun query(
        conditions: JmapFilter?,
        position: Int,
        limit: Int,
        arguments: Map<String, JsonPrimitive> = emptyMap(),
    ): QueryMethod {
        val extra = arguments + ("position" to JsonPrimitive(position))
        return QueryMethod(EmailType, account.id, filter(conditions), NEWEST_FIRST, limit, extra)
    }

    private suspend fun page(
        conditions: JmapFilter?,
        position: Int,
    ): Page {
        lateinit var query: JmapCall<QueryResult>
        lateinit var emails: JmapCall<GetResult<EmailObject>>
        val response =
            account.connection.send {
                query = call(query(conditions, position, limit))
                emails = getFound(query, EmailType, NEWSLETTER_PROPERTIES)
            }
        val found = response[query]
        // A server may cut a page shorter than asked, and then names the limit it applied.
        val full = found.ids.isNotEmpty() && found.ids.size >= (found.limit ?: limit.toLong())
        val read = response[emails]
        return Page(read.state, read.list, found.ids.size, full)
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
        val state: String,
        val emails: List<EmailObject>,
        val count: Int,
        val full: Boolean,
    )

    private companion object {
        const val PAGE = 100
        const val MAX_PAGES = 20
        val SAMPLE_PROPERTIES = listOf("id", "receivedAt")
    }
}
