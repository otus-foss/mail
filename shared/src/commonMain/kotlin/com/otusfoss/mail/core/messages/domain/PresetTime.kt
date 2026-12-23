package com.otusfoss.mail.core.messages.domain

import kotlinx.datetime.DatePeriod
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime
import kotlinx.datetime.atTime
import kotlinx.datetime.plus

/** A ready-made time of a sheet that picks when something happens, such as Send later or Remind me. */
enum class PresetTime { ThisEvening, TomorrowMorning, MondayMorning }

/**
 * The ready-made times offered at [now]: this evening before 17:00, tomorrow morning always, and
 * Monday morning from Friday to Sunday, each with its local time.
 */
fun presetTimes(now: LocalDateTime): List<Pair<PresetTime, LocalDateTime>> {
    val today = now.date
    val tomorrow = today.plus(DatePeriod(days = 1))
    val untilMonday = (DayOfWeek.MONDAY.ordinal - today.dayOfWeek.ordinal + DAYS_IN_WEEK) % DAYS_IN_WEEK
    return buildList {
        if (now.time < EVENING_CUTOFF) add(PresetTime.ThisEvening to today.atTime(EVENING))
        add(PresetTime.TomorrowMorning to tomorrow.atTime(MORNING))
        if (today.dayOfWeek in WEEKEND_AHEAD) {
            add(PresetTime.MondayMorning to today.plus(DatePeriod(days = untilMonday)).atTime(MORNING))
        }
    }
}

private const val EVENING_HOUR = 18
private const val EVENING_CUTOFF_HOUR = 17
private val EVENING = LocalTime(EVENING_HOUR, minute = 0)
private val EVENING_CUTOFF = LocalTime(EVENING_CUTOFF_HOUR, minute = 0)
private val WEEKEND_AHEAD = setOf(DayOfWeek.FRIDAY, DayOfWeek.SATURDAY, DayOfWeek.SUNDAY)
private const val DAYS_IN_WEEK = 7
