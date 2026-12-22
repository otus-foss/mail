package com.otusfoss.mail.core.dates.data

import com.otusfoss.mail.core.dates.domain.DateLine
import com.otusfoss.mail.core.dates.domain.clockTimes
import com.otusfoss.mail.core.dates.domain.dateLines
import com.otusfoss.mail.core.dates.domain.dateOrNull
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime

/**
 * What the [texts] of a mail print beside each day. Beside a day means on a line that writes it, on
 * the line before, or on the two after.
 */
internal class PrintedText(
    texts: List<String>,
) {
    private val sources by lazy { texts.map { text -> dateLines(text).map(::PrintedLine) } }
    private val days = mutableMapOf<LocalDate, List<PrintedLine>>()

    fun prints(day: LocalDate): Boolean = beside(day).isNotEmpty()

    /** Whether [clock] is printed beside [day] and no other is, leaving aside the item's own [end]. */
    fun onlyClock(
        day: LocalDate,
        clock: LocalTime,
        end: LocalTime?,
    ): Boolean {
        val clocks = beside(day).flatMapTo(mutableSetOf()) { it.clocks }
        return clock in clocks && clocks.all { it == clock || it == end }
    }

    fun midnight(day: LocalDate): Boolean = beside(day).any { it.midnight }

    private fun beside(day: LocalDate): List<PrintedLine> = days.getOrPut(day) { sources.flatMap { it.beside(day) } }
}

private class PrintedLine(
    val line: DateLine,
) {
    val clocks by lazy { line.clockTimes().toSet() }
    val midnight: Boolean get() = MIDNIGHT_PRINTED.containsMatchIn(line.folded)
}

private fun List<PrintedLine>.beside(day: LocalDate): List<PrintedLine> =
    indices
        .filter { this[it].line.writes(day) }
        .flatMap { it - LINES_BEFORE..it + LINES_AFTER }
        .distinct()
        .mapNotNull(::getOrNull)

/** A date without a year fits when its day and month do, and one with two readings when either does. */
private fun DateLine.writes(day: LocalDate): Boolean =
    dates.any { date -> date.readings.any { dateOrNull(it.year ?: day.year, it.month, it.day) == day } }

private const val LINES_BEFORE = 1
private const val LINES_AFTER = 2

/** "0.00" is a price more often than midnight, so it does not count. */
private val MIDNIGHT_PRINTED =
    Regex("""(?<![\d:.,'])(?:0?0:00(?![\d:])|0?0 ?uhr(?!\p{L}))|(?<!\p{L})midnight(?!\p{L})""")
