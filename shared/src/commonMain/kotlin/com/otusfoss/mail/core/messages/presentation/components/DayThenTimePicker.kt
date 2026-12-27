package com.otusfoss.mail.core.messages.presentation.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.otusfoss.core.dateformat.firstDayOfWeek
import com.otusfoss.core.designsystem.calendar.month.components.DateSheet
import com.otusfoss.core.designsystem.calendar.month.elements.CalendarDates
import com.otusfoss.core.designsystem.shared.dates.components.TimeWheelPicker
import com.otusfoss.core.settings.presentation.components.LocalDateFormatter
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime

/**
 * The date picker over [days], on [initialDay] with [today] marked, then the time picker with a
 * [confirmLabel] action, for a day that has [times]. It starts on [initialTime], or the nearest of
 * them. Choosing calls [onClose] and then [onPick], with no time for a day without times. Closing
 * the time picker returns to the date, and closing the date picker only calls [onClose]. A picked
 * day that [days] no longer holds, such as yesterday once midnight passed, goes back to the date
 * picker. In a sheet's content, both are pages of that sheet.
 */
@Composable
internal fun DayThenTimePicker(
    days: ClosedRange<LocalDate>,
    initialDay: LocalDate,
    confirmLabel: String,
    initialTime: LocalTime,
    times: (LocalDate) -> ClosedRange<LocalTime>?,
    onClose: () -> Unit,
    today: LocalDate = mailToday(),
    onPick: (LocalDate, LocalTime?) -> Unit,
) {
    var day by remember { mutableStateOf(initialDay) }
    var timing by remember { mutableStateOf(false) }
    val allowed = day.takeIf { timing && it in days }?.let(times)
    if (allowed == null) {
        val start = day.coerceIn(days)
        val dates = CalendarDates(today, start..start, firstDayOfWeek(), LocalDateFormatter.current, allowed = days)
        DateSheet(
            dates,
            onClose,
            {
                day = it
                timing = times(it) != null
                if (!timing) {
                    onClose()
                    onPick(it, null)
                }
            },
            title = "Choose date",
        )
    } else {
        TimeWheelPicker("Choose time", initialTime.coerceIn(allowed), allowed, confirmLabel, { timing = false }) {
            onClose()
            onPick(day, it)
        }
    }
}
