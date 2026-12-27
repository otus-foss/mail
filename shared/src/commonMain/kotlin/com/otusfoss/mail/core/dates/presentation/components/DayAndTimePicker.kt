package com.otusfoss.mail.core.dates.presentation.components

import androidx.compose.runtime.Composable
import com.otusfoss.mail.core.dates.domain.YEARS_AHEAD
import com.otusfoss.mail.core.messages.presentation.components.DayThenTimePicker
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime
import kotlinx.datetime.plus

/**
 * The pickers that change a date on [day]: a day from [today] on, then its time, only when it has
 * one. A day that is over already, such as the first day of a stay, stays in reach. The wheels show
 * whole minutes, and picking the minute that [time] is in keeps its seconds.
 */
@Composable
internal fun DayAndTimePicker(
    day: LocalDate,
    time: LocalTime?,
    today: LocalDate,
    onClose: () -> Unit,
    onPick: (LocalDate, LocalTime?) -> Unit,
) {
    val shown = time?.let { LocalTime(it.hour, it.minute) }
    val latest = maxOf(today.plus(YEARS_AHEAD, DateTimeUnit.YEAR), day)
    DayThenTimePicker(
        days = minOf(today, day)..latest,
        initialDay = day,
        confirmLabel = "Go",
        initialTime = shown ?: WHOLE_DAY.start,
        times = { time?.let { WHOLE_DAY } },
        onClose = onClose,
        today = today,
        onPick = { pickedDay, picked -> onPick(pickedDay, if (picked == shown) time else picked) },
    )
}

private const val LAST_HOUR = 23
private const val LAST_MINUTE = 59
private val WHOLE_DAY = LocalTime(0, 0)..LocalTime(LAST_HOUR, LAST_MINUTE)
