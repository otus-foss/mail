package com.otusfoss.mail.feature.inbox.data

import com.otusfoss.mail.core.messages.domain.MailMessage
import com.otusfoss.mail.core.messages.domain.MailScope
import com.otusfoss.mail.core.messages.domain.RowPlacement
import com.otusfoss.mail.core.reminders.domain.Reminder
import com.otusfoss.mail.core.reminders.domain.ReminderReason
import com.otusfoss.mail.core.reminders.domain.Reminders
import com.otusfoss.mail.core.reminders.domain.drop
import com.otusfoss.mail.core.reminders.domain.isAbout
import com.otusfoss.mail.core.reminders.domain.isSentIn
import com.otusfoss.mail.core.reminders.domain.isSetOn
import com.otusfoss.mail.feature.inbox.domain.InboxSnapshot
import com.otusfoss.mail.feature.inbox.domain.MailQuery
import com.otusfoss.mail.feature.inbox.domain.MailSource
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime

/**
 * [source] with the Reminders page, [remindersScope]: the mail and drafts that wait, the one that
 * comes back first on top.
 */
class RemindersSource(
    source: MailSource,
    private val reminders: Reminders,
    zone: () -> TimeZone = { TimeZone.currentSystemDefault() },
) : DevicePageSource(source, remindersScope, zone) {
    override suspend fun load(
        query: MailQuery,
        cached: Boolean,
    ): InboxSnapshot {
        val waiting =
            reminders
                .load()
                .values
                .filter { it.waits }
                .sortedBy { it.atMillis }
        val (checks, asked) = waiting.partition { it.reason is ReminderReason.NoReply }
        // A reply check is about the sent mail alone, so it has that mail's row, not its conversation's.
        val sent = rowsOf(checks.map { it.mail }.toSet(), cached, apart = true)
        val found = rowsOf(asked.map { it.mail }.toSet(), cached)
        if (!cached) waiting.filter { it.mail in sent.gone + found.gone }.forEach { reminders.drop(it) }
        val checked =
            sent.messages.mapNotNull { row -> checks.firstOrNull { it.isSetOn(row) }?.let { row.upcoming(it) } }
        val rows =
            found.messages.mapNotNull { row ->
                asked.firstOrNull { it.isAbout(row) && !it.isSentIn(row) }?.let { row.upcoming(it) }
            }
        return found.copy(
            messages = (checked + rows).distinctBy { it.id }.filter { query.keeps(it) }.sortedBy { it.placedBy?.at },
            unavailable = (sent.unavailable + found.unavailable).distinct(),
        )
    }

    private fun MailMessage.upcoming(reminder: Reminder): MailMessage =
        copy(placedBy = RowPlacement(reminder.at.toLocalDateTime(zone()), upcoming = true))
}

/** What the Reminders page loads. A folder page without folders must not load it, so it is its own scope. */
val remindersScope: MailScope = MailScope.Reminders
