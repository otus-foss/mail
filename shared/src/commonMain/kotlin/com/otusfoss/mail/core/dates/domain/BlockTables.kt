package com.otusfoss.mail.core.dates.domain

/*
 * A block set out as a table: headings over rows.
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
    val (dayColumn, timeColumn) = headings.dayAndTimeColumns(lines.getOrNull(index + 1)) ?: return emptyList()
    val rows =
        (index + 1..index + MOST_TABLE_ROWS)
            // A break inside a cell cuts the first row short after its day and time.
            .takeWhile {
                val cells = lines.getOrNull(it)?.cells?.size ?: 0
                cells == headings.cells.size ||
                    (it == index + 1 && cells in maxOf(dayColumn, timeColumn) + 1..<headings.cells.size)
            }
    // The whole table says what it is about, not the rows that happen to stand beside one.
    val table = index..(rows.lastOrNull() ?: index)
    val journey = headings.namesBothEnds()
    return rows
        .filter { nothingIsOff(lines[it].folded) }
        .mapNotNull { at ->
            val row = lines[at]
            val date = row.dates.singleOrNull { it.range.first in row.cells[dayColumn] } ?: return@mapNotNull null
            val cell = row.cells[timeColumn]
            val arrives = BlockWords.arrivalTime.containsMatchIn(row.folded.substring(cell))
            val time = headings.timeUnder(timeColumn, row).takeUnless { arrives }
            time?.let {
                val day = Day(at, date, date.range)
                lines.visit(day, it, table, context, journey = journey)?.markedIfMovedTo(lines, at, context)
            }
        }.firstOfEachDay()
}

/**
 * The columns that name the day and the best of the times, when this line is a table's headings.
 * With no heading of a time, the place a trip leaves from has it, as "Von" over "Zürich 06:55".
 */
private fun DateLine.dayAndTimeColumns(first: DateLine?): Pair<Int, Int>? {
    if (cells.size < 2 || dates.isNotEmpty()) return null
    val names = cells.map { folded.substring(it) }
    val day = names.indexOfFirst { BlockWords.dateHeading.matches(it) }
    val time =
        names.indices.filter { BlockWords.timeHeading.matches(names[it]) }.maxByOrNull { rank(names[it]) }
            ?: names.indices.firstOrNull {
                BlockWords.fromHeading.matches(names[it]) &&
                    first?.cells?.getOrNull(it)?.let(first::timeIn) != null
            }
    return time?.takeIf { day >= 0 }?.let { day to it }
}

/**
 * The time of [row] under the heading at [column]. Where the next heading is only "Time", its cell
 * belongs to this one, as in "Départ | Heure" over "Paris | 09:12".
 */
internal fun DateLine.timeUnder(
    column: Int,
    row: DateLine,
): EventTime? {
    val hasItsOwn = cells.getOrNull(column + 1)?.let { BlockWords.onlyTime.matches(folded.substring(it)) } == true
    val last = row.cells.getOrNull(column + 1)?.takeIf { hasItsOwn } ?: row.cells[column]
    return row.timeIn(row.cells[column].first..last.last)
}

/** Whether these headings say where a trip leaves from and where it goes. */
private fun DateLine.namesBothEnds(): Boolean {
    val names = cells.map { folded.substring(it) }
    return names.any(BlockWords.fromHeading::matches) && names.any(BlockWords.toHeading::matches)
}

/** A row with more cells than the headings of days and times over it: which of its times is meant? */
internal fun List<DateLine>.hasACellTooMany(index: Int): Boolean {
    val headings = getOrNull(index - 1) ?: return false
    return get(index).cells.size > headings.cells.size && headings.dayAndTimeColumns(get(index)) != null
}

internal fun List<Mention>.firstOfEachDay(): List<Mention> = distinctBy { it.days }.map { it.asDeparture() }
