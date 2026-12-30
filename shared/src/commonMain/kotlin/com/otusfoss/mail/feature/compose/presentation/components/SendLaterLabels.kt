package com.otusfoss.mail.feature.compose.presentation.components

import com.otusfoss.core.dateformat.DateFormatter
import com.otusfoss.core.dateformat.clockTime
import com.otusfoss.core.dateformat.shortWeekday
import com.otusfoss.mail.core.messages.domain.Draft
import com.otusfoss.mail.core.messages.presentation.weekdayLabel
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.daysUntil

/** When a scheduled message goes, with its date, as the panel shows it: "Mon Oct 19, 8:00". */
internal fun DateFormatter.sendTimeLabel(at: LocalDateTime): String = "${weekdayLabel(at.date)}, ${clockTime(at.time)}"

/** When a scheduled message goes, as the toast says: "Scheduled for Mon Oct 19, 8:00". */
internal fun DateFormatter.scheduledLabel(at: LocalDateTime): String = "Scheduled for ${sendTimeLabel(at)}"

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

/** The day a mail without a reply comes back, as the panel shows it: "Fri Nov 6 if no reply". */
internal fun DateFormatter.noReplyLabel(at: LocalDateTime): String = "${weekdayLabel(at.date)} if no reply"

/**
 * What the line above the bar says once a reminder is set for [remindAt], after the [files] if there
 * are any: "3 files, reminds Fri Nov 6", or "Reminds Fri Nov 6 if no reply". Null without a reminder.
 */
internal fun DateFormatter.planLabel(
    files: String?,
    remindAt: LocalDateTime?,
): String? =
    remindAt?.let { at ->
        if (files ==
            null
        ) {
            "Reminds ${noReplyLabel(at)}"
        } else {
            "$files, reminds ${weekdayLabel(at.date)}"
        }
    }

/** How many files the draft carries besides the images in its text, such as "3 files"; null for none. */
internal val Draft.filesLabel: String?
    get() =
        when (val count = attachments.count { !it.inline }) {
            0 -> null
            1 -> "1 file"
            else -> "$count files"
        }

/** The toast after scheduling for [at]: an edit that kept its time, [before], says only that. */
internal fun DateFormatter.scheduledToast(
    at: LocalDateTime,
    before: LocalDateTime?,
): String = if (at == before) "Edited scheduled mail" else scheduledLabel(at)

private const val DAYS_IN_WEEK = 7
