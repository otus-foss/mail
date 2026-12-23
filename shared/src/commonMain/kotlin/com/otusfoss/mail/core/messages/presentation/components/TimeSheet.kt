package com.otusfoss.mail.core.messages.presentation.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.otusfoss.core.designsystem.shared.dates.components.SpecificDatePicker
import com.otusfoss.core.designsystem.shared.dates.components.TimeWheelPicker
import com.otusfoss.core.designsystem.shared.overlays.components.SheetFrame
import com.otusfoss.core.designsystem.shared.overlays.elements.sheetBodyInset
import com.otusfoss.core.designsystem.shared.rows.components.GroupRow
import com.otusfoss.core.designsystem.shared.rows.components.RowGroup
import com.otusfoss.core.designsystem.theme.tokens.overlays.SheetTokens
import com.otusfoss.mail.core.messages.domain.MORNING
import com.otusfoss.mail.core.messages.domain.pickableTimes
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.atTime
import kotlinx.datetime.yearMonth
import org.jetbrains.compose.resources.DrawableResource

/**
 * A ready-made choice of a [TimeSheet]: its [label], with an [icon] when the sheet's rows have
 * them, the time it stands for as [value], and a check while it is in use, which is [checked].
 */
internal data class TimeSheetRow(
    val label: String,
    val icon: DrawableResource? = null,
    val value: String? = null,
    val checked: Boolean = false,
    val onChoose: () -> Unit,
)

/**
 * The Pick date and time row of a [TimeSheet], which offers the [times] and hands the chosen one
 * to [onPick]. [confirmLabel] names the time picker's button, and [checked] marks the row while a
 * picked time is in use.
 */
internal class TimePick(
    val times: ClosedRange<LocalDateTime>,
    val confirmLabel: String,
    val icon: DrawableResource? = null,
    val checked: Boolean = false,
    val onPick: (LocalDateTime) -> Unit,
)

/**
 * A sheet that picks a time: [presets], then a date and time from [pick], which is left out when it
 * has no times to offer. [clear] sits above them once a time is set and takes it back. Choosing
 * anything closes the sheet through [onDismiss].
 */
@Composable
internal fun TimeSheet(
    title: String,
    clear: TimeSheetRow?,
    presets: List<TimeSheetRow>,
    pick: TimePick,
    onDismiss: () -> Unit,
) {
    var picking by remember { mutableStateOf(false) }
    SheetFrame(title, onDismiss, done = null, closeButton = true) {
        Column(
            Modifier.sheetBodyInset(),
            verticalArrangement = Arrangement.spacedBy(SheetTokens.gap),
        ) {
            if (clear != null) TimeRows(listOf(clear), onDismiss)
            TimeRows(presets, onDismiss)
            if (!pick.times.isEmpty()) {
                val open = { picking = true }
                RowGroup(
                    listOf {
                        GroupRow(pick.icon, "Pick date and time", open, opens = true, checked = pick.checked)
                    },
                )
            }
        }
    }
    if (picking) {
        DateAndTimePicker(pick, onClose = { picking = false }) { at ->
            onDismiss()
            pick.onPick(at)
        }
    }
}

@Composable
private fun TimeRows(
    rows: List<TimeSheetRow>,
    onDismiss: () -> Unit,
) {
    RowGroup(
        rows.map { row ->
            {
                val choose = {
                    onDismiss()
                    row.onChoose()
                }
                GroupRow(row.icon, row.label, choose, value = row.value, checked = row.checked)
            }
        },
    )
}

/** The date picker, then the time picker for the chosen date, starting at 8:00 where that is allowed. */
@Composable
private fun DateAndTimePicker(
    pick: TimePick,
    onClose: () -> Unit,
    onPick: (LocalDateTime) -> Unit,
) {
    val earliest = pick.times.start
    val latest = pick.times.endInclusive
    var pickedDate by remember { mutableStateOf<LocalDate?>(null) }
    val date = pickedDate
    if (date == null) {
        SpecificDatePicker(
            earliest.date.yearMonth,
            earliest.date..latest.date,
            onDismiss = onClose,
            onConfirm = { pickedDate = it },
            initialDay = earliest.date.day,
        )
    } else {
        val allowed = pickableTimes(date, earliest, latest)
        TimeWheelPicker("Choose time", MORNING.coerceIn(allowed), allowed, pick.confirmLabel, onClose) { time ->
            onClose()
            onPick(date.atTime(time))
        }
    }
}
