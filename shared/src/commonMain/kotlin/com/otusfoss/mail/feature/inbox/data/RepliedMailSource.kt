package com.otusfoss.mail.feature.inbox.data

import com.otusfoss.mail.core.messages.domain.DateFilter
import com.otusfoss.mail.core.messages.domain.MailMessage
import com.otusfoss.mail.core.messages.domain.MailScope
import com.otusfoss.mail.core.messages.domain.OwnAddresses
import com.otusfoss.mail.core.messages.domain.ReadStatus
import com.otusfoss.mail.core.messages.domain.RowPlacement
import com.otusfoss.mail.core.messages.domain.UnreadReply
import com.otusfoss.mail.core.messages.domain.isOnTop
import com.otusfoss.mail.core.messages.domain.listedAt
import com.otusfoss.mail.core.messages.domain.listedQuietly
import com.otusfoss.mail.core.messages.domain.sharesThread
import com.otusfoss.mail.core.messages.domain.toReceivedAt
import com.otusfoss.mail.feature.inbox.domain.InboxFilters
import com.otusfoss.mail.feature.inbox.domain.InboxSnapshot
import com.otusfoss.mail.feature.inbox.domain.MailQuery
import com.otusfoss.mail.feature.inbox.domain.MailSource
import com.otusfoss.mail.feature.inbox.domain.upcomingFirst
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Duration.Companion.days
import kotlin.time.Instant

/**
 * [source] with the conversations that hold a new reply to the user on top of the Inbox's own list,
 * [ownScope] without a filter, below its tickets. A reply stays there for [REPLY_WAIT] after it
 * arrived, until it is read or answered. [own] gives the user's addresses, since a copy of their own
 * answer from another address can come back to the inbox.
 */
class RepliedMailSource(
    private val source: MailSource,
    private val own: suspend (loginId: String) -> OwnAddresses?,
    private val now: () -> Instant,
    private val zone: () -> TimeZone,
    private val ownScope: () -> MailScope,
) : MailSource by source {
    override suspend fun messages(
        scope: MailScope,
        query: MailQuery,
    ): InboxSnapshot = source.messages(scope, query).withReplies(scope, query, cached = false)

    override suspend fun cached(
        scope: MailScope,
        query: MailQuery,
    ): InboxSnapshot = source.cached(scope, query).withReplies(scope, query, cached = true)

    // A further page only goes back in time, so the recent unread mail is as the device has it.
    override suspend fun more(
        scope: MailScope,
        query: MailQuery,
    ): InboxSnapshot = source.more(scope, query).withReplies(scope, query, cached = true)

    private suspend fun InboxSnapshot.withReplies(
        scope: MailScope,
        query: MailQuery,
        cached: Boolean,
    ): InboxSnapshot {
        if (scope != ownScope() || query != MailQuery()) return this
        val time = now()
        val since = time - REPLY_WAIT
        val here = zone()
        val beyond = if (reaches(since, here)) emptyList() else rowsBeyond(scope, since..time, here, cached)
        val addresses =
            (messages + beyond)
                .filter { it.replyAfter(since) != null }
                .map { it.location.accountId }
                .distinct()
                .associateWith { own(it) }
        val onTop = { row: MailMessage ->
            row
                .replyAfter(since)
                ?.takeUnless { addresses[row.location.accountId]?.isMineAnywhere(it.sender.address) == true }
                ?.let { row.copy(placedBy = RowPlacement(it.arrived.toLocalDateTime(here), reply = it)) }
        }
        val replied = beyond.mapNotNull(onTop)
        val listed = messages.map { onTop(it) ?: it }
        return copy(messages = (listed + replied).upcomingFirst())
    }

    /** Whether the loaded pages hold all mail back to [since]. */
    private fun InboxSnapshot.reaches(
        since: Instant,
        here: TimeZone,
    ): Boolean {
        if (!hasMore) return true
        val oldest = messages.filterNot { it.isOnTop }.minOfOrNull { it.listedAt }
        return oldest != null && oldest < since.toLocalDateTime(here).toReceivedAt()
    }

    /** The rows of the unread mail of [time] that the loaded pages lack, as on a busy day. */
    private suspend fun InboxSnapshot.rowsBeyond(
        scope: MailScope,
        time: ClosedRange<Instant>,
        here: TimeZone,
        cached: Boolean,
    ): List<MailMessage> {
        val days = DateFilter.Range(time.start.toLocalDateTime(here).date, time.endInclusive.toLocalDateTime(here).date)
        val unread = MailQuery(InboxFilters(status = ReadStatus.Unread, date = days))
        val found = if (cached) source.cached(scope, unread) else source.messages(scope, unread)
        return found.messages.filterNot { row -> messages.any { it.sharesThread(row) } }
    }
}

/** The reply that puts this row on top, one that arrived after [since], unless a ticket holds it there. */
private fun MailMessage.replyAfter(since: Instant): UnreadReply? =
    conversation?.unreadReply?.takeIf { it.arrived > since && attributes.unread && !isOnTop && !listedQuietly }

/** How long after it arrived an unread reply stays on top. */
private val REPLY_WAIT = 3.days
