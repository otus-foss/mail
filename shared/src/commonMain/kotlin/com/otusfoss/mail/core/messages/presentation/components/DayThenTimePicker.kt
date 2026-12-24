package com.otusfoss.mail.core.messages.presentation.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.otusfoss.core.designsystem.shared.dates.components.SpecificDatePicker
import com.otusfoss.core.designsystem.shared.dates.components.TimeWheelPicker
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime
import kotlinx.datetime.yearMonth

/**
 * The date picker over [days], on [initialDay], then the time picker with a [confirmLabel] button,
 * for a day that has [times]. It starts on [initialTime], or the nearest of them. Choosing calls
 * [onClose] and then [onPick], with no time for a day without times. Closing either picker only
 * calls [onClose]. A picked day that [days] no longer holds, such as yesterday once midnight
 * passed, goes back to the date picker.
 */
@Composable
internal fun DayThenTimePicker(
    days: ClosedRange<LocalDate>,
    initialDay: LocalDate,
    confirmLabel: String,
    initialTime: LocalTime,
    times: (LocalDate) -> ClosedRange<LocalTime>?,
    onClose: () -> Unit,
    onPick: (LocalDate, LocalTime?) -> Unit,
) {
    var pickedDay by remember { mutableStateOf<LocalDate?>(null) }
    val day = pickedDay?.takeIf { it in days }
    val allowed = day?.let(times)
    if (allowed == null) {
        SpecificDatePicker(
            initialDay.yearMonth,
            days,
            onDismiss = onClose,
            onConfirm = {
                if (times(it) == null) {
                    onClose()
                    onPick(it, null)
                } else {
                    pickedDay = it
                }
            },
            initialDay = initialDay.day,
        )
    } else {
        TimeWheelPicker("Choose time", initialTime.coerceIn(allowed), allowed, confirmLabel, onClose) {
            onClose()
            onPick(day, it)
        }
    }
}
