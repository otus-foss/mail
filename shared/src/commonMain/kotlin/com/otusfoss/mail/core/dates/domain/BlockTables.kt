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
    val rows =
        (index + 1..index + MOST_TABLE_ROWS)
            .takeWhile { lines.getOrNull(it)?.cells?.size == headings.cells.size }
    // The whole table says what it is about, not the rows that happen to stand beside one.
    val table = index..(rows.lastOrNull() ?: index)
    return rows
        .filter { nothingIsOff(lines[it].folded) }
        .mapNotNull { at ->
            val row = lines[at]
            val date = row.dates.singleOrNull { it.range.first in row.cells[dayColumn] } ?: return@mapNotNull null
            val cell = row.cells[timeColumn]
            val arrives = BlockWords.arrivalTime.containsMatchIn(row.folded.substring(cell))
            val time = row.timeFrom(cell.first).takeUnless { arrives }
            time?.let { lines.visit(Day(at, date, date.range), it, table, context) }
        }.firstOfEachDay()
}

/** The columns that name the day and the best of the times, when this line is a table's headings. */
private fun DateLine.dayAndTimeColumns(): Pair<Int, Int>? {
    if (cells.size < 2 || dates.isNotEmpty()) return null
    val names = cells.map { folded.substring(it) }
    val day = names.indexOfFirst { BlockWords.dateHeading.matches(it) }
    val time = names.indices.filter { BlockWords.timeHeading.matches(names[it]) }.maxByOrNull { rank(names[it]) }
    return time?.takeIf { day >= 0 }?.let { day to it }
}

/**
 * "Outbound, Saturday 3 April" over rows that each open with a time: the first is when to leave.
 * A way back headed the same shows a trip, whatever else the mail says.
 */
internal fun tripDay(
    lines: List<DateLine>,
    index: Int,
    context: SourceContext,
): List<Mention> {
    val heading = lines[index]
    val date = heading.dates.singleOrNull()?.takeIf { BlockWords.outbound.containsMatchIn(heading.folded) }
    val time =
        lines
            .getOrNull(index + 1)
            ?.takeIf { it.cells.size > 1 && BlockWords.bareTime.matches(it.folded.substring(it.cells.first())) }
            ?.timeFrom(0)
    if (date == null || time == null) return emptyList()
    val day = Day(index, date, date.range)
    val roundTrip = lines.any { it.headsTheWayBack() } && !BlockWords.anotherMatter.containsMatchIn(context.subject)
    val found =
        if (roundTrip) {
            lines.outing(day, time, context)
        } else {
            lines.visit(day, time, index..index + 1, context)
        }
    return listOfNotNull(found).firstOfEachDay()
}

private fun DateLine.headsTheWayBack(): Boolean =
    dates.size == 1 && BlockWords.homeward.matches(folded.substring(cells.first()))

/**
 * "Pick-up" and "Drop-off" side by side, over two cells that each set a day above its time. The
 * cells come apart line by line, the first one first, and it is when to be there.
 */
internal fun pairDay(
    lines: List<DateLine>,
    index: Int,
    context: SourceContext,
): List<Mention> {
    val date = lines.getOrNull(index + 1)?.loneDate()
    if (date == null || !lines[index].isTwoTripEnds()) return emptyList()
    val time = lines.getOrNull(index + 2)?.takeIf { BlockWords.bareTime.matches(it.folded) }?.timeFrom(0)
    val found =
        time
            ?.takeUnless { BlockWords.anotherMatter.containsMatchIn(context.subject) }
            ?.let { lines.outing(Day(index + 1, date, date.range), it, context) }
    return listOfNotNull(found).firstOfEachDay()
}

private fun DateLine.isTwoTripEnds(): Boolean {
    val names = cells.filterNot { it.isEmpty() }.map { folded.substring(it) }
    return names.size == 2 && names.distinct().size == 2 && names.all(BlockWords.tripEnd::matches)
}

/** The one date of a line that holds nothing else than it and its weekday. */
private fun DateLine.loneDate(): WrittenDate? =
    dates.singleOrNull()?.takeIf {
        DAY_ALONE.matches(folded.substring(0, it.range.first)) && it.range.last == folded.lastIndex
    }

private fun List<Mention>.firstOfEachDay(): List<Mention> = distinctBy { it.days }.map { it.asDeparture() }

private val DAY_ALONE = Regex("""(?:\p{L}{2,10}\.?,? )?""")
