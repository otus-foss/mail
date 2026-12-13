package com.otusfoss.mail.core.tracking.presentation

import com.otusfoss.core.dateformat.DateFormatter
import com.otusfoss.core.dateformat.formatNamedDay
import com.otusfoss.mail.core.tracking.domain.ArrivalEstimate

internal fun ArrivalEstimate.dateLabel(dates: DateFormatter): String {
    val first = dates.formatNamedDay(day.monthDay)
    val last = lastDay ?: return first
    return if (day.month == last.month && day.day < last.day) {
        first.replaceFirst(day.day.toString(), "${day.day}–${last.day}")
    } else {
        "$first–${dates.formatNamedDay(last.monthDay)}"
    }
}
