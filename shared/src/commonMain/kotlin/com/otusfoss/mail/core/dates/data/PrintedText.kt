package com.otusfoss.mail.core.dates.data

import com.otusfoss.mail.core.dates.domain.DateLine
import com.otusfoss.mail.core.dates.domain.clockTimes
import com.otusfoss.mail.core.dates.domain.dateLines
import com.otusfoss.mail.core.dates.domain.dateOrNull
import com.otusfoss.mail.core.dates.domain.partRead
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime

/**
 * What the [texts] of a mail print beside each day, for a booking that starts by [words]. Beside a
 * day means on a line that writes it, and, when that line has no clock, on the line before or on the
 * two after, so that two legs on adjacent lines keep their own.
 */
internal class PrintedText(
    texts: List<String>,
    words: StartWords,
) {
    private val sources by lazy {
        texts.map { text -> dateLines(text.partRead().withoutSideClocks(words)).map(::PrintedLine) }
    }
    private val days = mutableMapOf<LocalDate, List<WrittenDay>>()

    fun prints(day: LocalDate): Boolean = writing(day).isNotEmpty()

    /** Whether [clock] is printed beside [day] and no other is, leaving aside the item's own [end]. */
    fun onlyClock(
        day: LocalDate,
        clock: LocalTime,
        end: LocalTime?,
    ): Boolean {
        val clocks = writing(day).flatMapTo(mutableSetOf()) { it.clocks() }
        return clock in clocks && clocks.all { it == clock || it == end }
    }

    fun midnight(day: LocalDate): Boolean = writing(day).any { written -> written.beside().any { it.midnight } }

    private fun writing(day: LocalDate): List<WrittenDay> =
        days.getOrPut(day) {
            sources.flatMap { lines ->
                lines.indices.filter { lines[it].line.writes(day) }.map { WrittenDay(lines, it) }
            }
        }
}

/** The line [at] of a source, which writes the day asked about. */
private class WrittenDay(
    val lines: List<PrintedLine>,
    val at: Int,
) {
    fun beside(): List<PrintedLine> = (at - LINES_BEFORE..at + LINES_AFTER).mapNotNull(lines::getOrNull)

    fun clocks(): Set<LocalTime> = lines[at].clocks.ifEmpty { clocksOf(without = lineOfAnEarlierDay()) }

    private fun clocksOf(without: PrintedLine?): Set<LocalTime> =
        beside().filter { it !== without }.flatMapTo(mutableSetOf()) { it.clocks }

    /**
     * The line above, when it belongs to a day written further up and this day's own clocks follow
     * it: the arrival of the leg before.
     */
    private fun lineOfAnEarlierDay(): PrintedLine? {
        val above = lines.getOrNull(at - 1) ?: return null
        val earlier =
            (at - DAY_REACH until at).any {
                lines
                    .getOrNull(it)
                    ?.line
                    ?.dates
                    ?.isNotEmpty() == true
            }
        val follows = (at + 1..at + LINES_AFTER).any { lines.getOrNull(it)?.clocks?.isNotEmpty() == true }
        return above.takeIf { earlier && follows }
    }
}

private class PrintedLine(
    val line: DateLine,
) {
    val clocks by lazy { line.clockTimes().toSet() }
    val midnight: Boolean get() = MIDNIGHT_PRINTED.containsMatchIn(line.folded)
}

/**
 * Whether this line writes [day] other than as a deadline for cancelling. A date without a year fits
 * when its day and month do, and one with two readings when either does.
 */
private fun DateLine.writes(day: LocalDate): Boolean =
    dates.any { date ->
        date.readings.any { dateOrNull(it.year ?: day.year, it.month, it.day) == day } &&
            !endsCancelling(sentenceText(date.range))
    }

private fun endsCancelling(sentence: String): Boolean =
    CANCELLING.containsMatchIn(sentence) && LIMIT.containsMatchIn(sentence)

private const val LINES_BEFORE = 1
private const val LINES_AFTER = 2
private const val DAY_REACH = 3
private val CANCELLING = Regex("""(?<![\p{L}])(?:cancel|stornier|storno|annul|disdett|disdir)""")
private val LIMIT = Regex("""(?<![\p{L}])(?:until|till|before|by|up to|bis|vor|jusqu|avant|entro|fino)(?![\p{L}])""")

/** "0.00" is a price more often than midnight, so it does not count. */
private val MIDNIGHT_PRINTED =
    Regex("""(?<![\d:.,'])(?:0?0:00(?![\d:])|0?0 ?uhr(?!\p{L}))|(?<!\p{L})midnight(?!\p{L})""")
