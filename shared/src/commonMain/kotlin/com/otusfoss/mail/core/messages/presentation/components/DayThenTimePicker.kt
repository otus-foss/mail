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

/** The time step of a [DayThenTimePicker]: it starts on [initial] and offers the [allowed] times. */
internal class TimeStep(
    val initial: LocalTime,
    val allowed: ClosedRange<LocalTime>,
)

/**
 * The date picker over [days], on [initialDay], then the time picker with a [confirmLabel] button,
 * for a day that [time] answers a step for. Choosing calls [onClose] and then [onPick], with no time
 * where there was no step. Closing either picker only calls [onClose].
 */
@Composable
internal fun DayThenTimePicker(
    days: ClosedRange<LocalDate>,
    initialDay: LocalDate,
    confirmLabel: String,
    time: (LocalDate) -> TimeStep?,
    onClose: () -> Unit,
    onPick: (LocalDate, LocalTime?) -> Unit,
) {
    var pickedDay by remember { mutableStateOf<LocalDate?>(null) }
    val day = pickedDay
    val step = day?.let(time)
    if (step == null) {
        SpecificDatePicker(
            initialDay.yearMonth,
            days,
            onDismiss = onClose,
            onConfirm = {
                if (time(it) == null) {
                    onClose()
                    onPick(it, null)
                } else {
                    pickedDay = it
                }
            },
            initialDay = initialDay.day,
        )
    } else {
        TimeWheelPicker("Choose time", step.initial, step.allowed, confirmLabel, onClose) {
            onClose()
            onPick(day, it)
        }
    }
}
