package com.otusfoss.mail.core.messages.presentation

import com.otusfoss.core.dateformat.DateFormatter
import com.otusfoss.core.dateformat.formatNamedDay
import com.otusfoss.core.dateformat.shortWeekday
import com.otusfoss.mail.core.messages.domain.ReceivedAt
import kotlinx.datetime.DatePeriod
import kotlinx.datetime.LocalDate
import kotlinx.datetime.plus

/**
 * When a message arrived, as the Read view's date pill says it: the time today, "Yesterday", the
 * weekday within the last week, then the day and month, with the year when it is not this year.
 */
fun DateFormatter.shortLabel(
    received: ReceivedAt,
    today: LocalDate,
): String {
    val date = LocalDate.parse(received.date)
    return recentDayLabel(date, received.time, today) ?: formatNamedDay(date, withYear = date.year != today.year)
}

/** A day with its weekday, such as "Fri 29 Jan", or with [withYear] "Fri 29 Jan 2027". */
fun DateFormatter.weekdayLabel(
    date: LocalDate,
    withYear: Boolean = false,
): String = "${shortWeekday(date.dayOfWeek)} ${formatNamedDay(date, withYear)}"

/** A day with its weekday, and the year when it is not that of [today]. */
fun DateFormatter.weekdayLabel(
    date: LocalDate,
    today: LocalDate,
): String = weekdayLabel(date, withYear = date.year != today.year)

/**
 * Whether a coming day, such as a bill's, names its year as of [today]: only in another year and
 * six months or more ahead. Nearer than that, day and month say which day is meant, so a row stays
 * short in December. A day gone by names any year but this one.
 */
fun namesYear(
    date: LocalDate,
    today: LocalDate,
): Boolean = date.year != today.year && (date < today || date >= today.plus(DatePeriod(months = 6)))

/** A coming day with its weekday, such as "Thu 28 Jan", and its year as [namesYear] says. */
fun DateFormatter.comingDayLabel(
    date: LocalDate,
    today: LocalDate,
): String = weekdayLabel(date, withYear = namesYear(date, today))

/** The full timestamp the date pill opens, such as "Oct 12, 2026, 09:14". */
fun DateFormatter.fullLabel(received: ReceivedAt): String =
    "${formatNamedDay(LocalDate.parse(received.date), withYear = true)}, ${received.time}"

/**
 * Where a page sits in its conversation, counted from the oldest message: the pages run newest
 * first, so [index] 0 of [count] 6 is "6/6 · 12 Oct".
 */
fun positionDetail(
    index: Int,
    count: Int,
    date: String,
): String = "${threadNumber(index, count)}/$count · $date"

/** The place in its conversation, oldest first, of the page at [index] of [count] newest-first pages. */
fun threadNumber(
    index: Int,
    count: Int,
): Int = count - index
