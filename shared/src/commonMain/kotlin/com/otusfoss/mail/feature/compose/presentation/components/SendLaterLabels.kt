package com.otusfoss.mail.feature.compose.presentation.components

import com.otusfoss.core.dateformat.DateFormatter
import com.otusfoss.core.dateformat.clockTime
import com.otusfoss.core.dateformat.shortWeekday
import com.otusfoss.mail.core.messages.presentation.weekdayLabel
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.daysUntil

/** When a scheduled message goes, with its date, as the notice and toast say: "Scheduled for Mon Oct 19, 8:00". */
internal fun DateFormatter.scheduledLabel(at: LocalDateTime): String =
    "Scheduled for ${weekdayLabel(at.date)}, ${clockTime(at.time)}"

/**
 * When a mail without a reply comes back, as the Remind if no reply sheet shows it: the weekday
 * within the next six days, such as "Mon, 8:00", or a date such as "Fri Nov 6, 8:00".
 */
internal fun DateFormatter.replyWaitLabel(
    at: LocalDateTime,
    now: LocalDateTime,
): String {
    val soon = now.date.daysUntil(at.date) in 1..<DAYS_IN_WEEK
    val day = if (soon) shortWeekday(at.dayOfWeek) else weekdayLabel(at.date)
    return "$day, ${clockTime(at.time)}"
}

/** The day a mail without a reply comes back, as the notice says: "Reminds Fri Nov 6 if no reply". */
internal fun DateFormatter.remindsLabel(at: LocalDateTime): String = "Reminds ${weekdayLabel(at.date)} if no reply"

/** The toast after scheduling for [at]: an edit that kept its time, [before], says only that. */
internal fun DateFormatter.scheduledToast(
    at: LocalDateTime,
    before: LocalDateTime?,
): String = if (at == before) "Edited scheduled mail" else scheduledLabel(at)

private const val DAYS_IN_WEEK = 7
