package com.otusfoss.mail.feature.compose.presentation.components

import androidx.compose.runtime.Composable
import com.otusfoss.core.settings.presentation.components.LocalDateFormatter
import com.otusfoss.mail.core.messages.domain.REPLY_WAITS
import com.otusfoss.mail.core.messages.domain.ReplyWait
import com.otusfoss.mail.core.messages.domain.earliestPick
import com.otusfoss.mail.core.messages.domain.remindAt
import com.otusfoss.mail.core.messages.presentation.components.TimePick
import com.otusfoss.mail.core.messages.presentation.components.TimeSheet
import com.otusfoss.mail.core.messages.presentation.components.TimeSheetRow
import com.otusfoss.mail.feature.compose.presentation.DraftReminder
import kotlinx.datetime.DatePeriod
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.plus

/**
 * Picks how long the mail of [reminder] waits for a reply once it goes out: three days, a week, two
 * weeks, or until a date and time within a year. The wait in use has a check, and Don't remind
 * takes it back.
 */
@Composable
internal fun ReplyWaitSheet(
    reminder: DraftReminder,
    onDismiss: () -> Unit,
) {
    val dates = LocalDateFormatter.current
    val now = reminder.now
    val sentAt = reminder.sentAt
    val wait = reminder.wait
    val latest = LocalDateTime(sentAt.date.plus(DatePeriod(years = 1)), sentAt.time)
    TimeSheet(
        "Remind if no reply",
        clear = TimeSheetRow("Don't remind") { reminder.choose(null) }.takeIf { wait != null },
        presets =
            REPLY_WAITS.map { preset ->
                val at = dates.replyWaitLabel(preset.remindAt(sentAt), now)
                TimeSheetRow(preset.label, value = at, checked = wait == preset) { reminder.choose(preset) }
            },
        pick =
            TimePick(
                earliestPick(sentAt)..latest,
                "Remind",
                checked = wait is ReplyWait.Until,
            ) { at -> reminder.choose(ReplyWait.Until(at)) },
        onDismiss = onDismiss,
    )
}

private val ReplyWait.Days.label: String
    get() =
        when (days) {
            DAYS_IN_WEEK -> "In a week"
            2 * DAYS_IN_WEEK -> "In two weeks"
            else -> "In $days days"
        }

private const val DAYS_IN_WEEK = 7
