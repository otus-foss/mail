package com.otusfoss.mail.core.dates.presentation

import com.otusfoss.core.dateformat.DateFormatter
import com.otusfoss.core.dateformat.clockTime
import com.otusfoss.core.dateformat.formatNamedDay
import com.otusfoss.mail.core.dates.domain.DateKind
import com.otusfoss.mail.core.dates.domain.MailDate
import com.otusfoss.mail.core.messages.presentation.comingDayLabel
import com.otusfoss.mail.core.messages.presentation.namesYear
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime
import kotlinx.datetime.daysUntil

/** What a tap on a date does, for screen readers. */
internal const val SHOW_DATE = "Show the date"

/**
 * What a date is and when, as the open mail and its sheet title it: "Due Fri 29 Jan", or for an event
 * "Fri 12 Mar, 20:00", at the time the mail prints. The year shows as [namesYear] says.
 */
fun DateFormatter.dateTitle(
    date: MailDate,
    today: LocalDate,
): String = listOfNotNull(date.kind.word, dayLabel(date.day, date.time, today)).joinToString(" ")

/** A day with its time when it has one, such as "Fri 12 Mar, 20:00". */
fun DateFormatter.dayLabel(
    day: LocalDate,
    time: LocalTime?,
    today: LocalDate,
): String = comingDayLabel(day, today) + time?.let { ", ${clockTime(it)}" }.orEmpty()

/**
 * The words of a list row's pill for [date] as of [today]: "Due today", "Renews tomorrow",
 * "Trial ends 1 Feb", or for an event "Today" or "12 Mar". The year shows as [namesYear] says.
 */
fun DateFormatter.pillWords(
    date: MailDate,
    today: LocalDate,
): String {
    val day =
        when (today.daysUntil(date.day)) {
            0 -> "today"
            1 -> "tomorrow"
            else -> formatNamedDay(date.day, withYear = namesYear(date.day, today))
        }
    return date.kind.word?.let { "$it $day" } ?: day.replaceFirstChar(Char::uppercaseChar)
}

/**
 * The words of the pill on a row that is on top of the Inbox for its event: "Today" or
 * [SHORT_TOMORROW], with the time it starts when it has one, such as "Tmrw, 14:30". Null for a
 * deadline and for an event of another day.
 */
fun DateFormatter.ticketWords(
    date: MailDate,
    today: LocalDate,
): String? {
    val day =
        when (today.daysUntil(date.day).takeIf { date.kind == DateKind.Event }) {
            0 -> "Today"
            1 -> SHORT_TOMORROW
            else -> return null
        }
    return day + date.time?.let { ", ${clockTime(it)}" }.orEmpty()
}

/** "Tomorrow" where a pill has a time to fit as well. */
internal const val SHORT_TOMORROW = "Tmrw"

/** How far [day] is from [today], always in days: "Today", "Tomorrow", or "In 5 days". */
fun daysAway(
    day: LocalDate,
    today: LocalDate,
): String =
    when (val days = today.daysUntil(day)) {
        0 -> "Today"
        1 -> "Tomorrow"
        else -> "In $days days"
    }

private val DateKind.word: String?
    get() =
        when (this) {
            DateKind.Due -> "Due"
            DateKind.Renewal -> "Renews"
            DateKind.TrialEnd -> "Trial ends"
            DateKind.Event -> null
        }
