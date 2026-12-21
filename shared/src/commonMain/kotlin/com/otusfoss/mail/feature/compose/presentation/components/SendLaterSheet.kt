package com.otusfoss.mail.feature.compose.presentation.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import com.otusfoss.core.designsystem.resources.Res
import com.otusfoss.core.designsystem.resources.symbol_edit_calendar
import com.otusfoss.core.designsystem.resources.symbol_light_mode
import com.otusfoss.core.designsystem.resources.symbol_send
import com.otusfoss.core.designsystem.resources.symbol_wb_twilight
import com.otusfoss.core.designsystem.resources.symbol_work
import com.otusfoss.core.settings.presentation.components.LocalDateFormatter
import com.otusfoss.mail.core.messages.domain.earliestPick
import com.otusfoss.mail.core.messages.presentation.components.TimePick
import com.otusfoss.mail.core.messages.presentation.components.TimeSheet
import com.otusfoss.mail.core.messages.presentation.components.TimeSheetRow
import com.otusfoss.mail.feature.compose.domain.SendLaterChoice
import com.otusfoss.mail.feature.compose.domain.sendLaterChoices
import kotlinx.datetime.LocalDateTime

/**
 * Picks when the server sends the message: this evening, tomorrow morning, Monday morning, or a
 * date and time from the next five-minute step up to [latest]; earlier times never show.
 * Choosing one runs [onSchedule] with the local time and closes the sheet. With a time already
 * [chosen], Send now clears it.
 */
@Composable
internal fun SendLaterSheet(
    now: LocalDateTime,
    latest: LocalDateTime,
    chosen: LocalDateTime?,
    onSchedule: (LocalDateTime?) -> Unit,
    onDismiss: () -> Unit,
) {
    val dates = LocalDateFormatter.current
    val earliest = remember(now) { earliestPick(now) }
    val sendNow = TimeSheetRow("Send now", Res.drawable.symbol_send) { onSchedule(null) }
    TimeSheet(
        "Send later",
        clear = sendNow.takeIf { chosen != null },
        presets =
            sendLaterChoices(now)
                .filter { it.second <= latest }
                .map { (choice, at) ->
                    TimeSheetRow(choice.label, choice.symbol, dates.sendLaterLabel(at, now)) { onSchedule(at) }
                },
        // A limit shorter than the next pickable step leaves nothing to pick.
        pick = TimePick(earliest..latest, "Schedule", Res.drawable.symbol_edit_calendar, onPick = onSchedule),
        onDismiss = onDismiss,
    )
}

private val SendLaterChoice.label: String
    get() =
        when (this) {
            SendLaterChoice.ThisEvening -> "This evening"
            SendLaterChoice.TomorrowMorning -> "Tomorrow morning"
            SendLaterChoice.MondayMorning -> "Monday morning"
        }

private val SendLaterChoice.symbol
    get() =
        when (this) {
            SendLaterChoice.ThisEvening -> Res.drawable.symbol_wb_twilight
            SendLaterChoice.TomorrowMorning -> Res.drawable.symbol_light_mode
            SendLaterChoice.MondayMorning -> Res.drawable.symbol_work
        }
