package com.otusfoss.mail.core.dates.presentation.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.otusfoss.core.designsystem.resources.Res
import com.otusfoss.core.designsystem.resources.symbol_calendar_today
import com.otusfoss.core.designsystem.resources.symbol_schedule
import com.otusfoss.core.designsystem.shared.controls.elements.UiAction
import com.otusfoss.core.designsystem.shared.input.elements.InputField
import com.otusfoss.core.designsystem.shared.overlays.components.SheetFrame
import com.otusfoss.core.designsystem.shared.overlays.elements.sheetInset
import com.otusfoss.core.designsystem.shared.rows.components.SheetRow
import com.otusfoss.core.designsystem.theme.colors.OtusColors
import com.otusfoss.core.designsystem.theme.tokens.overlays.SheetTokens
import com.otusfoss.core.settings.presentation.components.LocalDateFormatter
import com.otusfoss.mail.core.calendars.domain.CalendarChoice
import com.otusfoss.mail.core.calendars.presentation.components.CalendarSheet
import com.otusfoss.mail.core.calendars.presentation.components.tint
import com.otusfoss.mail.core.dates.domain.CalendarEntry
import com.otusfoss.mail.core.dates.domain.DateSpan
import com.otusfoss.mail.core.dates.domain.movedTo
import com.otusfoss.mail.core.dates.domain.titleWithinLimit
import com.otusfoss.mail.core.dates.presentation.dayLabel
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime

/**
 * The sheet that puts a date in the calendar. It starts from [draft], with one of [calendars], and
 * shows the device's clock as of [today]. Save hands what is on screen to [onSave]; closing saves
 * nothing.
 */
@Composable
fun EventSheet(
    draft: CalendarEntry,
    calendars: List<CalendarChoice>,
    today: LocalDate,
    onSave: (CalendarEntry) -> Unit,
    onDismiss: () -> Unit,
) {
    var entry by remember(draft) { mutableStateOf(draft) }
    var pickingTime by remember { mutableStateOf(false) }
    var pickingCalendar by remember { mutableStateOf(false) }
    val calendar = calendars.firstOrNull { it.id == entry.calendarId } ?: calendars.first()
    val save =
        UiAction("Save", enabled = entry.title.isNotBlank()) {
            onSave(entry.copy(title = entry.title.trim(), calendarId = calendar.id))
            onDismiss()
        }
    SheetFrame("Add to calendar", onDismiss, done = save) {
        Column(
            Modifier.verticalScroll(rememberScrollState()).padding(bottom = SheetTokens.inset),
            verticalArrangement = Arrangement.spacedBy(SheetTokens.gap),
        ) {
            InputField(
                "Title",
                entry.title,
                { entry = entry.copy(title = titleWithinLimit(it)) },
                Modifier.sheetInset(),
            )
            Column {
                TimeRow(entry.span, today) { pickingTime = true }
                CalendarRow(calendar, onPick = { pickingCalendar = true }.takeIf { calendars.size > 1 })
            }
        }
        if (pickingTime) {
            DayAndTimePicker(entry.span.firstDay, entry.span.startTime, today, { pickingTime = false }) { day, time ->
                entry = entry.copy(span = entry.span.movedTo(day, time))
            }
        }
        if (pickingCalendar) {
            CalendarSheet(calendars, calendar, { entry = entry.copy(calendarId = it.id) }) { pickingCalendar = false }
        }
    }
}

@Composable
private fun TimeRow(
    span: DateSpan,
    today: LocalDate,
    onPick: () -> Unit,
) {
    val value = LocalDateFormatter.current.dayLabel(span.firstDay, span.startTime, today)
    SheetRow(Res.drawable.symbol_schedule, "Date and time", onPick, value = value, opens = true)
}

/** The calendar the event goes to; [onPick] is null when there is no other. */
@Composable
private fun CalendarRow(
    calendar: CalendarChoice,
    onPick: (() -> Unit)?,
) {
    SheetRow(
        Res.drawable.symbol_calendar_today,
        "Calendar",
        onPick,
        value = calendar.name,
        opens = onPick != null,
        valueTint = calendar.tint.tint ?: OtusColors.text2,
    )
}

/** The time the event starts; null when it takes whole days. */
private val DateSpan.startTime: LocalTime? get() = (this as? DateSpan.Timed)?.start?.time
