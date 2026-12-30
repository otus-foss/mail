package com.otusfoss.mail.feature.inbox.data

import com.otusfoss.mail.core.messages.domain.MailMessage
import com.otusfoss.mail.core.messages.domain.MailScope
import com.otusfoss.mail.core.messages.domain.RowPlacement
import com.otusfoss.mail.core.reminders.domain.Reminder
import com.otusfoss.mail.core.reminders.domain.Reminders
import com.otusfoss.mail.core.reminders.domain.drop
import com.otusfoss.mail.core.reminders.domain.isAbout
import com.otusfoss.mail.core.reminders.domain.isSentIn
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
        val found = rowsOf(waiting.map { it.mail }.toSet(), cached)
        if (!cached) found.gone.forEach { reminders.drop(it) }
        val rows =
            found.messages.mapNotNull { row ->
                waiting.firstOrNull { it.isAbout(row) && !it.isSentIn(row) }?.let { row.upcoming(it) }
            }
        return InboxSnapshot(rows.filter { query.keeps(it) }.sortedBy { it.placedBy?.at })
    }

    private fun MailMessage.upcoming(reminder: Reminder): MailMessage =
        copy(placedBy = RowPlacement(reminder.at.toLocalDateTime(zone()), upcoming = true))
}

/** What the Reminders page loads: no folder, since its mail is wherever the user left it. */
val remindersScope: MailScope = MailScope.Folders(emptySet())
