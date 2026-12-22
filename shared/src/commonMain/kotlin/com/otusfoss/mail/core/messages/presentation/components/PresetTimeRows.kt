package com.otusfoss.mail.core.messages.presentation.components

import androidx.compose.runtime.Composable
import com.otusfoss.core.dateformat.DateFormatter
import com.otusfoss.core.dateformat.clockTime
import com.otusfoss.core.dateformat.formatRelative
import com.otusfoss.core.dateformat.shortWeekday
import com.otusfoss.core.designsystem.resources.Res
import com.otusfoss.core.designsystem.resources.symbol_light_mode
import com.otusfoss.core.designsystem.resources.symbol_wb_twilight
import com.otusfoss.core.designsystem.resources.symbol_work
import com.otusfoss.core.settings.presentation.components.LocalDateFormatter
import com.otusfoss.mail.core.messages.domain.PresetTime
import com.otusfoss.mail.core.messages.domain.presetTimes
import com.otusfoss.mail.core.messages.presentation.comingDayLabel
import kotlinx.datetime.DatePeriod
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.plus

/**
 * The ready-made times a [TimeSheet] offers at [now], each with its time, and a check on the [chosen]
 * one. None is offered past [latest], nor at [taken], a moment another row of the sheet stands for.
 */
@Composable
internal fun presetTimeRows(
    now: LocalDateTime,
    chosen: LocalDateTime? = null,
    latest: LocalDateTime? = null,
    taken: LocalDateTime? = null,
    onChoose: (LocalDateTime) -> Unit,
): List<TimeSheetRow> {
    val dates = LocalDateFormatter.current
    return presetTimes(now)
        .filter { (_, at) -> at != taken && (latest == null || at <= latest) }
        .map { (preset, at) ->
            TimeSheetRow(preset.label, preset.symbol, dates.presetTimeLabel(at, now), checked = at == chosen) {
                onChoose(at)
            }
        }
}

/**
 * When a sheet's ready-made time is: "Today, 18:00", tomorrow's weekday such as "Sat, 8:00", or a
 * date such as "Mon Oct 19, 8:00".
 */
internal fun DateFormatter.presetTimeLabel(
    at: LocalDateTime,
    now: LocalDateTime,
): String {
    val day =
        when (at.date) {
            now.date -> formatRelative(at.date, today = now.date)
            now.date.plus(DatePeriod(days = 1)) -> shortWeekday(at.dayOfWeek)
            else -> comingDayLabel(at.date, now.date)
        }
    return "$day, ${clockTime(at.time)}"
}

private val PresetTime.label: String
    get() =
        when (this) {
            PresetTime.ThisEvening -> "This evening"
            PresetTime.TomorrowMorning -> "Tomorrow morning"
            PresetTime.MondayMorning -> "Monday morning"
        }

private val PresetTime.symbol
    get() =
        when (this) {
            PresetTime.ThisEvening -> Res.drawable.symbol_wb_twilight
            PresetTime.TomorrowMorning -> Res.drawable.symbol_light_mode
            PresetTime.MondayMorning -> Res.drawable.symbol_work
        }
