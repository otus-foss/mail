package com.otusfoss.mail.feature.inbox.data

import com.otusfoss.core.jmap.JmapCall
import com.otusfoss.core.jmap.JmapConnections
import com.otusfoss.core.jmap.JmapException
import com.otusfoss.core.jmap.JmapFilter
import com.otusfoss.core.jmap.QueryMethod
import com.otusfoss.core.jmap.QueryResult
import com.otusfoss.core.jmap.login.JmapLogin
import com.otusfoss.mail.core.mail.EmailType
import com.otusfoss.mail.core.mail.MailAccount
import com.otusfoss.mail.core.mail.mailAccount
import com.otusfoss.mail.core.mailbox.MailFolder
import com.otusfoss.mail.core.mailbox.Mailboxes
import com.otusfoss.mail.core.messages.domain.MailScope
import com.otusfoss.mail.core.messages.domain.ReadStatus
import com.otusfoss.mail.feature.inbox.domain.MailQuery
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.datetime.TimeZone
import kotlinx.serialization.json.JsonPrimitive
import kotlin.time.Clock

/**
 * Counts the rows a query finds on the server, for the filter panel: conversations, or emails in
 * folders that list each email apart, such as Scheduled. The cache can't:
 * it holds only the pages loaded so far. Read conversations get no count: a row is read only when
 * every email it lists is, which the server's `\$seen` filter does not ask.
 */
internal class JmapMailCounts(
    private val connections: JmapConnections,
    private val mailboxes: Mailboxes,
    private val zone: () -> TimeZone,
    private val clock: Clock,
) {
    /**
     * Sums each of [logins]' totals; null when none could be counted. [instead] may count a login
     * whose server finds nothing.
     */
    suspend fun count(
        logins: List<JmapLogin>,
        scope: MailScope,
        query: MailQuery,
        instead: suspend (loginId: String) -> Long? = { null },
    ): Long? {
        val now = clock.now()
        val totals =
            coroutineScope {
                logins
                    .mapNotNull { login -> emailConditions(query, login.id, now, zone())?.let { login to it } }
                    .map { (login, conditions) ->
                        async {
                            val total = countLogin(login, scope, query, conditions)
                            if (total == 0L) instead(login.id) ?: total else total
                        }
                    }.awaitAll()
            }
        val counted = totals.filterNotNull()
        // Nothing found while a login has no count is no answer, or Show would read "No mails".
        return counted.sum().takeIf { it > 0 || counted.size == totals.size }
    }

    private suspend fun countLogin(
        login: JmapLogin,
        scope: MailScope,
        query: MailQuery,
        conditions: List<JmapFilter>,
    ): Long? =
        try {
            val account = connections.mailAccount(login)
            val chosen = scope.chosen(mailboxes.of(account), login.id, query)
            when {
                chosen.isEmpty() -> 0L
                query.filters.status == ReadStatus.Read && chosen.any { it.listsConversations } -> null
                else -> queried(account, chosen, conditions)
            }
        } catch (expected: JmapException) {
            // A login that cannot be counted leaves the others' sum.
            null
        }

    /** The [chosen] folders' total; null when the server answers no total for one of its queries. */
    private suspend fun queried(
        account: MailAccount,
        chosen: List<MailFolder>,
        conditions: List<JmapFilter>,
    ): Long? {
        lateinit var queries: List<JmapCall<QueryResult>>
        // A query collapses conversations in all of its folders or in none, as a search does.
        val response =
            account.connection.send {
                queries =
                    chosen.groupBy { it.listsConversations }.map { (conversations, together) ->
                        val filter = mailFilter(together.map { it.id }, conditions)
                        call(QueryMethod(EmailType, account.id, filter, limit = 0, extra = count(conversations)))
                    }
            }
        return queries.mapNotNull { response[it].total }.takeIf { it.size == queries.size }?.sum()
    }

    private companion object {
        /** Only the number of matching conversations or emails (RFC 8620, section 5.5; RFC 8621, section 4.4.3). */
        fun count(conversations: Boolean) =
            mapOf("calculateTotal" to JsonPrimitive(true), "collapseThreads" to JsonPrimitive(conversations))
    }
}
