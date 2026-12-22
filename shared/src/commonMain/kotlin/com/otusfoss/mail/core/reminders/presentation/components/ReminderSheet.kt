package com.otusfoss.mail.core.reminders.presentation.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import com.otusfoss.core.designsystem.resources.Res
import com.otusfoss.core.designsystem.resources.symbol_edit_calendar
import com.otusfoss.core.designsystem.resources.symbol_notifications_off
import com.otusfoss.mail.core.messages.domain.earliestPick
import com.otusfoss.mail.core.messages.presentation.components.TimePick
import com.otusfoss.mail.core.messages.presentation.components.TimeSheet
import com.otusfoss.mail.core.messages.presentation.components.TimeSheetRow
import com.otusfoss.mail.core.messages.presentation.components.presetTimeRows
import kotlinx.datetime.DatePeriod
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.plus

/**
 * Picks when a mail or draft comes back: the ready-made times of Send later, or a date and time
 * within a year. The time in use, [chosen], has a check, and Remove reminder takes it back through
 * [onRemind] with null.
 */
@Composable
internal fun ReminderSheet(
    now: LocalDateTime,
    chosen: LocalDateTime?,
    onRemind: (LocalDateTime?) -> Unit,
    onDismiss: () -> Unit,
) {
    val earliest = remember(now) { earliestPick(now) }
    val latest = LocalDateTime(now.date.plus(DatePeriod(years = 1)), now.time)
    val presets = presetTimeRows(now, chosen, onChoose = onRemind)
    val remove = TimeSheetRow("Remove reminder", Res.drawable.symbol_notifications_off) { onRemind(null) }
    TimeSheet(
        "Remind me",
        clear = remove.takeIf { chosen != null },
        presets = presets,
        pick =
            TimePick(
                earliest..latest,
                "Set reminder",
                Res.drawable.symbol_edit_calendar,
                checked = chosen != null && presets.none { it.checked },
                onPick = onRemind,
            ),
        onDismiss = onDismiss,
    )
}
