package com.otusfoss.mail.core.reminders.presentation.components

import com.otusfoss.core.dateformat.DateFormatter
import com.otusfoss.core.dateformat.clockTime
import com.otusfoss.mail.core.messages.presentation.comingDayLabel
import kotlinx.datetime.DatePeriod
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.plus

/** The toast after setting a reminder: "Reminds you today, 18:00", or a date as in "on Mon Oct 19, 8:00". */
internal fun DateFormatter.remindsLabel(
    at: LocalDateTime,
    now: LocalDateTime,
): String {
    val day =
        when (at.date) {
            now.date -> "today"
            now.date.plus(DatePeriod(days = 1)) -> "tomorrow"
            else -> "on ${comingDayLabel(at.date, now.date)}"
        }
    return "Reminds you $day, ${clockTime(at.time)}"
}
