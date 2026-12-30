package com.otusfoss.mail.feature.inbox.data

import com.otusfoss.mail.core.messages.domain.MailMessage
import com.otusfoss.mail.core.messages.domain.MailScope
import com.otusfoss.mail.core.messages.domain.QuickFacet
import com.otusfoss.mail.core.messages.domain.toLocalDateTime
import com.otusfoss.mail.feature.inbox.domain.InboxSnapshot
import com.otusfoss.mail.feature.inbox.domain.MailQuery
import com.otusfoss.mail.feature.inbox.domain.MailSource
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant
import kotlin.time.Clock

/**
 * [source] with a page of its own, [page]: mail the device knows all of, from whatever folder it is
 * in, so the page has no further pages and its filters run here. Every other list passes through
 * unchanged.
 */
abstract class DevicePageSource(
    private val source: MailSource,
    private val page: MailScope,
    protected val zone: () -> TimeZone,
) : MailSource by source {
    /** The page's rows that [query] keeps, in the page's order; from the device alone while [cached]. */
    protected abstract suspend fun load(
        query: MailQuery,
        cached: Boolean,
    ): InboxSnapshot

    final override suspend fun messages(
        scope: MailScope,
        query: MailQuery,
    ): InboxSnapshot = if (isPage(scope, query)) load(query, cached = false) else source.messages(scope, query)

    final override suspend fun cached(
        scope: MailScope,
        query: MailQuery,
    ): InboxSnapshot = if (isPage(scope, query)) load(query, cached = true) else source.cached(scope, query)

    final override suspend fun more(
        scope: MailScope,
        query: MailQuery,
    ): InboxSnapshot = if (isPage(scope, query)) load(query, cached = false) else source.more(scope, query)

    final override suspend fun count(
        scope: MailScope,
        query: MailQuery,
    ): Long? =
        if (isPage(scope, query)) {
            load(query, cached = true).messages.size.toLong()
        } else {
            source.count(scope, query)
        }

    /** Folders chosen in a search take the page's place, as on a folder's page. */
    private fun isPage(
        scope: MailScope,
        query: MailQuery,
    ): Boolean = scope == page && !query.filters.hasFolderOverride

    /**
     * Whether [row] passes the filters of [query]. A size or a Bcc recipient, which rows do not
     * tell, passes none.
     */
    protected fun MailQuery.keeps(row: MailMessage): Boolean {
        val loginId = row.location.accountId
        // The conversation tells whether a reply is awaited, which keepsLoaded checks.
        val told = copy(filters = filters.with(QuickFacet.AwaitingReply, on = false))
        val check = localCheck(told, loginId, Clock.System.now(), zone())
        val fromList = row.conversation?.reply?.lastIsList == true
        val listed = ListedRow(row, row.received.toLocalDateTime().toInstant(zone()), fromList)
        return reads(loginId) && filters.keepsLoaded(row) && check?.invoke(listed) == true
    }
}
