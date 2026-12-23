package com.otusfoss.mail.core.dates.domain

import kotlinx.datetime.LocalDate

/*
 * A course's numbered dates or a tour's numbered days: "1 | 25.05.2027 | 17:45" in a table, or
 * "Day 1, Tuesday 14 September" over the day's programme. A settled mail's series starts on the first
 * of them that is still to come.
 */

/** The first day still to come of the series [lines] number from one, with its time. */
internal fun seriesStart(
    lines: List<DateLine>,
    context: SourceContext,
): Mention? {
    val series =
        lines.indices
            .mapNotNull { lines.numberedDay(it, context) }
            .dropWhile { it.number != 1 }
            .withIndex()
            .takeWhile { (at, day) -> day.number == at + 1 }
            .map { it.value }
    return series
        .takeIf { found -> found.map { it.days }.distinct().size > 1 }
        ?.firstOrNull { day -> day.days.any { it > context.arrived } }
        ?.mention
}

private class NumberedDay(
    val number: Int,
    val days: Set<LocalDate>,
    val mention: Mention,
)

/** A line that opens with its number and its day, with the time beside it or opening the next line. */
private fun List<DateLine>.numberedDay(
    at: Int,
    context: SourceContext,
): NumberedDay? {
    val line = get(at)
    val date = line.dates.singleOrNull() ?: return null
    val number = NUMBERED.matchEntire(line.folded.substring(0, date.range.first))?.groupValues?.get(1)
    val beside = line.timeAfter(date.range.last)
    val time = beside ?: getOrNull(at + 1)?.openingTime()
    // A row that goes on in words may be a list of anything that falls due.
    val bare = line.folded.substring(beside?.end ?: (date.range.last + 1)).none { it.isLetter() }
    val days = possibleDays(date, context.arrived, DateKind.Event)
    val mention =
        time
            ?.takeIf { number != null && bare && nothingIsOff(line.folded) }
            ?.let { line.mention(date, Cue(DateKind.Event, date.range, time = it), follows = false, context) }
    return mention?.let { NumberedDay(checkNotNull(number).toInt(), days.orEmpty(), it) }
}

/** The time a line of a day's programme opens with. */
private fun DateLine.openingTime(): EventTime? =
    takeIf { dates.isEmpty() && BlockWords.bareTime.matchesAt(folded, 0) }?.timeFrom(0)

private val NUMBERED = Regex("""(?:(?:day|tag|jour|giorno) )?(\d{1,2})[.):]? ?""")
