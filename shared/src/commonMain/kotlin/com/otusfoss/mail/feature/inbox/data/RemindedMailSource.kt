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
import com.otusfoss.mail.core.remoteimages.domain.MessageKey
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
        val (waiting, back) = all.partition { it.waits }
        val returned = stillBack(back.sortedByDescending { it.back?.atMillis }, cached)
        val beyond = rowsBeyond(returned.filter { messages.none(it::isAbout) }, cached)
        val shown =
            messages.filterNot { row ->
                // A mail that came back after the conversation was put away shows, and that reminder waits on.
                waiting.any { later ->
                    later.hides(row, here) && returned.none { it.isAbout(row) && it.cameBackAfter(later) }
                }
            }
        val rows =
            (shown + beyond)
                .map { row -> returned.firstOrNull { it.isAbout(row) }?.let { row.returnedBy(it, here) } ?: row }
        return copy(messages = rows.withinLoaded(this).upcomingFirst())
    }

    /**
     * The [returned] reminders whose own mail is still where it came back. Mail that was in the inbox
     * then and has left it since was filed elsewhere, so it stays away, as does a sent draft. A load
     * from the server, not one from the device's copy ([cached]), also drops those and the reminders
     * of deleted mail, and leaves out the ones whose mail it cannot find.
     */
    private suspend fun stillBack(
        returned: List<Reminder>,
        cached: Boolean,
    ): List<Reminder> {
        if (returned.isEmpty()) return returned
        // The Inbox's own load has just brought every login's mail up to date.
        val found = source.rowsOf(returned.map { it.mail }.toSet(), cached, listed = true, apart = true)
        val own = found.messages.associateBy { MessageKey(it.location.accountId, it.emailId) }
        val ended = returned.filter { it.mail in found.gone || own[it.mail]?.let(it::hasLeft) == true }
        if (!cached) ended.forEach { reminders.drop(it) }
        return returned.filter { it !in ended && (cached || it.mail in own) }
    }

    /** The rows of [returned] mail that the list does not hold. */
    private suspend fun rowsBeyond(
        returned: List<Reminder>,
        cached: Boolean,
    ): List<MailMessage> =
        if (returned.isEmpty()) {
            emptyList()
        } else {
            source.rowsOf(returned.map { it.mail }.toSet(), cached, listed = true).messages
        }
}

private fun Reminder.cameBackAfter(later: Reminder): Boolean = back?.let { it.atMillis > later.setMillis } == true

/** Whether [own], the row of the reminder's mail, is no longer where that mail came back. */
private fun Reminder.hasLeft(own: MailMessage): Boolean =
    isSentIn(own) || (back?.inInbox == true && own.location.mailboxRole != MailboxRole.Inbox)

/** These rows without the ones placed below the last row [loaded] has while more remain, which a later page brings. */
private fun List<MailMessage>.withinLoaded(loaded: InboxSnapshot): List<MailMessage> {
    // A row on top for its date can be far older than the loaded pages, and says nothing about them.
    val rows = loaded.messages.filterNot { it.isDated }
    val end = rows.minOfOrNull { it.listedMoment }.takeIf { loaded.hasMore } ?: return this
    return filter { it.isDated || it.listedMoment >= end }
}
