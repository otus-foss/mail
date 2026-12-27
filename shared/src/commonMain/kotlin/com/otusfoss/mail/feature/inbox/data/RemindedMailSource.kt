package com.otusfoss.mail.feature.inbox.data

import com.otusfoss.mail.core.mailbox.MailboxRole
import com.otusfoss.mail.core.messages.domain.MailMessage
import com.otusfoss.mail.core.messages.domain.MailScope
import com.otusfoss.mail.core.messages.domain.isDated
import com.otusfoss.mail.core.messages.domain.listedMoment
import com.otusfoss.mail.core.reminders.domain.Reminder
import com.otusfoss.mail.core.reminders.domain.Reminders
import com.otusfoss.mail.core.reminders.domain.drop
import com.otusfoss.mail.core.reminders.domain.hides
import com.otusfoss.mail.core.reminders.domain.isAbout
import com.otusfoss.mail.core.reminders.domain.isSentIn
import com.otusfoss.mail.core.reminders.domain.returnedBy
import com.otusfoss.mail.feature.inbox.domain.InboxSnapshot
import com.otusfoss.mail.feature.inbox.domain.MailQuery
import com.otusfoss.mail.feature.inbox.domain.MailSource
import com.otusfoss.mail.feature.inbox.domain.upcomingFirst
import kotlinx.datetime.TimeZone

/**
 * [source] with what the [reminders] change in the Inbox's own list, [ownScope] without a filter:
 * the mail that waits is left out, and the mail that came back is placed by when it did, from
 * whatever folder it is in. Every other list passes through unchanged.
 */
class RemindedMailSource(
    private val source: MailSource,
    private val reminders: Reminders,
    private val zone: () -> TimeZone = { TimeZone.currentSystemDefault() },
    private val ownScope: () -> MailScope,
) : MailSource by source {
    override suspend fun messages(
        scope: MailScope,
        query: MailQuery,
    ): InboxSnapshot = source.messages(scope, query).reminded(scope, query, cached = false)

    override suspend fun cached(
        scope: MailScope,
        query: MailQuery,
    ): InboxSnapshot = source.cached(scope, query).reminded(scope, query, cached = true)

    override suspend fun more(
        scope: MailScope,
        query: MailQuery,
    ): InboxSnapshot = source.more(scope, query).reminded(scope, query, cached = false)

    private suspend fun InboxSnapshot.reminded(
        scope: MailScope,
        query: MailQuery,
        cached: Boolean,
    ): InboxSnapshot {
        val ownList = scope == ownScope() && query == MailQuery()
        val all = if (ownList) reminders.load().values else emptyList()
        if (all.isEmpty()) return this
        val here = zone()
        val returned = all.filterNot { it.waits }.sortedByDescending { it.back?.atMillis }
        val beyond = beyondList(returned.filter { messages.none(it::isAbout) }, cached)
        val rows =
            (messages.filterNot { row -> all.any { it.hides(row, here) } } + beyond)
                .map { row -> returned.firstOrNull { it.isAbout(row) }?.let { row.returnedBy(it, here) } ?: row }
        return copy(messages = rows.withinLoaded(this).upcomingFirst())
    }

    /**
     * The rows of [returned] mail that the list does not hold. Mail that was in the inbox when it
     * came back and has left it since was filed elsewhere, so it stays away, as does a sent draft.
     * A load from the server, not one from the device's copy ([cached]), also drops the reminders
     * with no row left.
     */
    private suspend fun beyondList(
        returned: List<Reminder>,
        cached: Boolean,
    ): List<MailMessage> {
        if (returned.isEmpty()) return emptyList()
        // The Inbox's own load has just brought every login's mail up to date.
        val found = source.rowsOf(returned.map { it.mail }.toSet(), cached, listed = true)
        val filed = returned.filter { found.messages.any(it::hasLeft) }
        if (!cached) (found.gone + filed.map { it.mail }).forEach { reminders.drop(it) }
        return found.messages.filterNot { row -> filed.any { it.isAbout(row) } }
    }
}

private fun Reminder.hasLeft(row: MailMessage): Boolean =
    isSentIn(row) || (back?.inInbox == true && isAbout(row) && row.location.mailboxRole != MailboxRole.Inbox)

/** These rows without the ones placed below the last row [loaded] has while more remain, which a later page brings. */
private fun List<MailMessage>.withinLoaded(loaded: InboxSnapshot): List<MailMessage> {
    // A row on top for its date can be far older than the loaded pages, and says nothing about them.
    val rows = loaded.messages.filterNot { it.isDated }
    val end = rows.minOfOrNull { it.listedMoment }.takeIf { loaded.hasMore } ?: return this
    return filter { it.isDated || it.listedMoment >= end }
}
