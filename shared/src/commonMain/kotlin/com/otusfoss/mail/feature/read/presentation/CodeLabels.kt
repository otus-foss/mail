package com.otusfoss.mail.feature.read.presentation

import com.otusfoss.core.dateformat.DateFormatter
import com.otusfoss.core.dateformat.clockTime
import com.otusfoss.mail.core.messages.presentation.components.datedDay
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime

/**
 * What a code's strip says about the end of its code, whose last working minute is [end]: "Valid
 * until 14:32", or once [expired] "Expired at 14:32". On another day than [today] it gives the date,
 * as in "Expired Sun 24 Jan, 14:32", and the year when that is not this year.
 */
internal fun DateFormatter.codeEndLabel(
    end: LocalDateTime,
    today: LocalDate,
    expired: Boolean,
): String {
    val time = clockTime(end.time)
    if (end.date == today) return if (expired) "Expired at $time" else "Valid until $time"
    val day = datedDay(end.date, withYear = end.date.year != today.year)
    return if (expired) "Expired $day, $time" else "Valid until $day, $time"
}
