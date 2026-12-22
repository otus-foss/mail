package com.otusfoss.mail.feature.inbox.data

import com.otusfoss.mail.core.messages.domain.MailMessage
import com.otusfoss.mail.core.messages.domain.MailScope
import com.otusfoss.mail.core.messages.domain.QuickFacet
import com.otusfoss.mail.core.messages.domain.RowPlacement
import com.otusfoss.mail.core.messages.domain.toLocalDateTime
import com.otusfoss.mail.core.reminders.domain.Reminder
import com.otusfoss.mail.core.reminders.domain.Reminders
import com.otusfoss.mail.core.reminders.domain.drop
import com.otusfoss.mail.core.reminders.domain.isAbout
import com.otusfoss.mail.core.reminders.domain.isSentIn
import com.otusfoss.mail.feature.inbox.domain.InboxSnapshot
import com.otusfoss.mail.feature.inbox.domain.MailQuery
import com.otusfoss.mail.feature.inbox.domain.MailSource
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Clock

/**
 * [source] with the Reminders page, [remindersScope]: the mail and drafts that wait, from whatever
 * folder they are in, the one that comes back first on top. The device knows them all, so the page
 * has no further pages and its filters run here. Every other list passes through unchanged.
 */
class RemindersSource(
    private val source: MailSource,
    private val reminders: Reminders,
    private val zone: () -> TimeZone = { TimeZone.currentSystemDefault() },
) : MailSource by source {
    override suspend fun messages(
        scope: MailScope,
        query: MailQuery,
    ): InboxSnapshot = if (isPage(scope, query)) waiting(query, cached = false) else source.messages(scope, query)

    override suspend fun cached(
        scope: MailScope,
        query: MailQuery,
    ): InboxSnapshot = if (isPage(scope, query)) waiting(query, cached = true) else source.cached(scope, query)

    override suspend fun more(
        scope: MailScope,
        query: MailQuery,
    ): InboxSnapshot = if (isPage(scope, query)) waiting(query, cached = false) else source.more(scope, query)

    override suspend fun count(
        scope: MailScope,
        query: MailQuery,
    ): Long? =
        if (isPage(scope, query)) {
            waiting(query, cached = true).messages.size.toLong()
        } else {
            source.count(scope, query)
        }

    /** Folders chosen in a search take the page's place, as on a folder's page. */
    private fun isPage(
        scope: MailScope,
        query: MailQuery,
    ): Boolean = scope == remindersScope && !query.filters.hasFolderOverride

    private suspend fun waiting(
        query: MailQuery,
        cached: Boolean,
    ): InboxSnapshot {
        val waiting =
            reminders
                .load()
                .values
                .filter { it.waits }
                .sortedBy { it.atMillis }
        val found = source.rowsOf(waiting.map { it.mail }.toSet(), cached)
        if (!cached) found.gone.forEach { reminders.drop(it) }
        val rows =
            found.messages.mapNotNull { row ->
                waiting.firstOrNull { it.isAbout(row) && !it.isSentIn(row) }?.let { row.upcoming(it) }
            }
        return InboxSnapshot(rows.filter { it.isKeptBy(query) }.sortedBy { it.placedBy?.at })
    }

    private fun MailMessage.upcoming(reminder: Reminder): MailMessage =
        copy(placedBy = RowPlacement(reminder.at.toLocalDateTime(zone()), upcoming = true))

    /**
     * Whether the row passes the filters of [query]. A size or a Bcc recipient, which rows do not
     * tell, passes none.
     */
    private fun MailMessage.isKeptBy(query: MailQuery): Boolean {
        val loginId = location.accountId
        // The conversation tells whether a reply is awaited, which keepsLoaded checks.
        val told = query.copy(filters = query.filters.with(QuickFacet.AwaitingReply, on = false))
        val check = localCheck(told, loginId, Clock.System.now(), zone())
        val fromList = conversation?.reply?.lastIsList == true
        val row = ListedRow(this, received.toLocalDateTime().toInstant(zone()), fromList)
        return query.reads(loginId) && query.filters.keepsLoaded(this) && check?.invoke(row) == true
    }
}

/** What the Reminders page loads: no folder, since its mail is wherever the user left it. */
val remindersScope: MailScope = MailScope.Folders(emptySet())
