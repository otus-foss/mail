package com.otusfoss.mail.core.reminders.presentation.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import com.otusfoss.core.designsystem.resources.Res
import com.otusfoss.core.designsystem.resources.symbol_edit_calendar
import com.otusfoss.core.designsystem.resources.symbol_notifications_off
import com.otusfoss.core.settings.presentation.components.LocalDateFormatter
import com.otusfoss.mail.core.messages.domain.earliestPick
import com.otusfoss.mail.core.messages.presentation.components.LocalMailClock
import com.otusfoss.mail.core.messages.presentation.components.ReadyTime
import com.otusfoss.mail.core.messages.presentation.components.TimePick
import com.otusfoss.mail.core.messages.presentation.components.TimeSheet
import com.otusfoss.mail.core.messages.presentation.components.TimeSheetRow
import com.otusfoss.mail.core.messages.presentation.components.presetTimeLabel
import com.otusfoss.mail.core.messages.presentation.components.presetTimeRows
import com.otusfoss.mail.core.reminders.presentation.ReminderChoice
import kotlinx.datetime.DatePeriod
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.plus
import kotlinx.datetime.toLocalDateTime

/**
 * Picks when a mail or draft comes back: the ready-made times of Send later, or a date and time
 * within a year. The time in use, [chosen], has a check, and Remove reminder takes it back through
 * [onRemind] with null. A [first] time of the caller's leads the ready-made ones while it is still
 * ahead, in place of any of them at the same moment.
 */
@Composable
fun ReminderSheet(
    now: LocalDateTime,
    chosen: LocalDateTime?,
    onRemind: (LocalDateTime?) -> Unit,
    onDismiss: () -> Unit,
    first: ReadyTime? = null,
) {
    val earliest = remember(now) { earliestPick(now) }
    val latest = LocalDateTime(now.date.plus(DatePeriod(years = 1)), now.time)
    val lead = first?.takeIf { it.at > now }
    val presets =
        listOfNotNull(lead?.row(now, chosen, onRemind)) +
            presetTimeRows(now, chosen, taken = lead?.at, onChoose = onRemind)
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

@Composable
private fun ReadyTime.row(
    now: LocalDateTime,
    chosen: LocalDateTime?,
    onChoose: (LocalDateTime) -> Unit,
): TimeSheetRow {
    val value = LocalDateFormatter.current.presetTimeLabel(at, now)
    return TimeSheetRow(label, icon, value, checked = at == chosen) { onChoose(at) }
}

/** The sheet for what [choice] asks, while it asks something. */
@Composable
internal fun ReminderSheet(choice: ReminderChoice) {
    val request = choice.request ?: return
    val all by choice.all.collectAsState()
    // The app's clock, so that a time that passes while the sheet is open leaves it.
    val clock = LocalMailClock.current
    val now = clock?.now?.toLocalDateTime(clock.deviceZone) ?: remember(request) { choice.nowHere() }
    ReminderSheet(
        now,
        request.chosen(all?.values.orEmpty()),
        onRemind = { at ->
            choice.close()
            request.onChoose(at)
        },
        onDismiss = choice::close,
        first = request.first(),
    )
}
