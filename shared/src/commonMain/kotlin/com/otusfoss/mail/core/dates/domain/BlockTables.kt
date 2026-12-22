package com.otusfoss.mail.core.dates.domain

/*
 * A block set out as a table: headings over rows, or a trip's day over rows of times.
 */

/**
 * The rows under headings that name a column of days and one of times. Of several rows on one day
 * the first says when to be there, and a row of arrivals says nothing.
 */
internal fun tableDays(
    lines: List<DateLine>,
    index: Int,
    context: SourceContext,
): List<Mention> {
    val headings = lines[index]
    val (dayColumn, timeColumn) = headings.dayAndTimeColumns() ?: return emptyList()
    return (index + 1..index + MOST_TABLE_ROWS)
        .asSequence()
        .takeWhile { lines.getOrNull(it)?.cells?.size == headings.cells.size }
        .mapNotNull { at ->
            val row = lines[at]
            val date = row.dates.singleOrNull { it.range.first in row.cells[dayColumn] } ?: return@mapNotNull null
            val cell = row.cells[timeColumn]
            val arrives = BlockWords.arrivalTime.containsMatchIn(row.folded.substring(cell))
            val time = row.timeFrom(cell.first).takeUnless { arrives }
            time?.let { lines.visit(Day(at, date, date.range), it, index..at, context) }
        }.toList()
        .firstOfEachDay()
}

/** The columns that name the day and the best of the times, when this line is a table's headings. */
private fun DateLine.dayAndTimeColumns(): Pair<Int, Int>? {
    if (cells.size < 2 || dates.isNotEmpty()) return null
    val names = cells.map { folded.substring(it) }
    val day = names.indexOfFirst { BlockWords.dateHeading.matches(it) }
    val time = names.indices.filter { BlockWords.timeHeading.matches(names[it]) }.maxByOrNull { rank(names[it]) }
    return time?.takeIf { day >= 0 }?.let { day to it }
}

/** "Outbound, Saturday 3 April" over rows that each open with a time: the first is when to leave. */
internal fun tripDay(
    lines: List<DateLine>,
    index: Int,
    context: SourceContext,
): List<Mention> {
    val heading = lines[index]
    val found =
        heading.dates.singleOrNull()?.takeIf { BlockWords.outbound.containsMatchIn(heading.folded) }?.let { date ->
            lines
                .getOrNull(index + 1)
                ?.takeIf { it.cells.size > 1 && BlockWords.bareTime.matches(it.folded.substring(it.cells.first())) }
                ?.timeFrom(0)
                ?.let { lines.visit(Day(index, date, date.range), it, index..index + 1, context) }
        }
    return listOfNotNull(found).firstOfEachDay()
}

private fun List<Mention>.firstOfEachDay(): List<Mention> = distinctBy { it.days }.map { it.asDeparture() }
