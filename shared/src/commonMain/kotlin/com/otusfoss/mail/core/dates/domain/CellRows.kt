package com.otusfoss.mail.core.dates.domain

import com.otusfoss.mail.core.text.folded
import com.otusfoss.mail.core.text.wholeWords

/*
 * The rows under headings whose cells are known: a value belongs to the heading of its column.
 */

/**
 * Each date that stands in a column of dates. A row with more or fewer cells than the headings ends
 * the table, since nothing tells which heading a value of it stands under.
 */
internal fun DateLine.byPlace(rows: Sequence<DateLine>): Sequence<Pair<DateColumn, DateLine>> {
    val columns = columnsByPlace()
    val status = cells.indexOfFirst { STATUS_HEADING.matches(folded.substring(it)) }
    return rows
        .takeWhile { it.cells.size == cells.size && it.text.length <= LONGEST_ROW }
        .filterNot { it.isSettledRow(status) }
        .flatMap { row ->
            columns
                .filterNot { it.silent }
                .mapNotNull { column -> row.under(column)?.let { column to it } }
                .ifEmpty { listOfNotNull(row.timedTrip(columns)) }
        }
}

private fun DateLine.columnsByPlace(): List<DateColumn> {
    val columns =
        cells.mapIndexedNotNull { place, cell ->
            val words = folded.substring(cell)
            words
                .headingsOfDates()
                .maxByOrNull { it.count() }
                ?.let {
                    column(
                        text.substring(cell).substring(it),
                        words.substring(it),
                        place,
                        NEW.containsMatchIn(words),
                    )
                }
        }
    val replaced = columns.filter { it.replaces }.map { it.label.folded() }.toSet()
    return columns.filterNot { !it.replaces && it.label.folded() in replaced }
}

/** The heading of [column] over the one date in its cell of this row. */
private fun DateLine.under(column: DateColumn): DateLine? {
    val date = dateIn(column) ?: return null
    return DateLine("${column.label}: ${text.substring(date.range.first, cells[column.place].last + 1)}")
}

private fun DateLine.dateIn(column: DateColumn): WrittenDate? =
    dates.singleOrNull {
        it.range.first in
            cells[column.place]
    }

/**
 * A trip's row may name its day in a column of its own and only a time under "Departure". The first
 * such time is the one to leave at.
 */
private fun DateLine.timedTrip(columns: List<DateColumn>): Pair<DateColumn, DateLine>? {
    val day = columns.filter { it.silent }.firstNotNullOfOrNull { dateIn(it) } ?: return null
    return columns
        .filter { it.travels }
        .firstOrNull { OPENS_WITH_TIME.containsMatchIn(folded.substring(cells[it.place])) }
        ?.let { it to DateLine("${it.label}: ${text.substring(day.range)} ${text.substring(cells[it.place])}") }
}

private val NEW = wholeWords(listOf("new", "neue[rsn]?", "neu", "nouveau", "nouvelle", "nuov[oa]"))
private val OPENS_WITH_TIME = Regex("""^\d{1,2}(?::\d\d|h\d\d| ?uhr)""")
