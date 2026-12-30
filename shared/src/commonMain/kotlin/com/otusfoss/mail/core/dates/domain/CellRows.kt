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
    val status = statusColumn()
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
            val said = words.headingsOfDates().maxByOrNull { it.count() } ?: words.indices.takeIf { isPhrase(cell) }
            said?.let {
                column(
                    label = text.substring(cell).substring(it),
                    said = words.substring(it),
                    place = place,
                    replaces = NEW.containsMatchIn(words),
                    heading = words,
                )
            }
        }
    val replaced = columns.filter { it.replaces }.map { it.label.folded() }.toSet()
    return columns.filterNot { !it.replaces && it.label.folded() in replaced }
}

/**
 * Whether the heading in [cell] is itself what a date is read by, as "Verlängert sich am" is: its
 * words and a date say something that the heading does not have to be listed for.
 */
private fun DateLine.isPhrase(cell: IntRange): Boolean {
    if (cell.isEmpty()) return false
    val heading = DateLine("${text.substring(cell)}: ")
    return heading.cuesBefore().any {
        it.range.first == 0 && heading.folded.substring(it.range.last + 1).trim(' ', ':') in LEADS_TO_A_DAY
    }
}

/** The heading of [column] over the one date in its cell of this row. */
private fun DateLine.under(column: DateColumn): DateLine? {
    // "June 2, 4 and 11" is a list of days, and no one of them is the heading's.
    val date = dateIn(column)?.takeUnless { MORE_DAYS.matchesAt(folded, it.range.last + 1) } ?: return null
    return DateLine("${column.label}: ${text.substring(date.range.first, cells[column.place].last + 1)}")
}

private fun DateLine.dateIn(column: DateColumn): WrittenDate? =
    dates.singleOrNull {
        it.range.first in
            cells[column.place]
    }

/**
 * A trip's row may name its day in a column of its own and only a time under "Departure". Where that
 * one is empty beside an arrival, only the day is known.
 */
private fun DateLine.timedTrip(columns: List<DateColumn>): Pair<DateColumn, DateLine>? {
    val day = columns.filter { it.isTheRowsDay }.firstNotNullOfOrNull { dateIn(it) } ?: return null
    val timed = columns.filter { it.travels && OPENS_WITH_TIME.containsMatchIn(folded.substring(cells[it.place])) }
    val leaving = columns.firstOrNull { BlockWords.leavingColumn.matches(it.label.folded()) }
    val start = leaving ?: timed.firstOrNull()
    val time = start?.takeIf { it in timed }?.let { text.substring(cells[it.place]) }.orEmpty()
    return start?.takeIf { timed.isNotEmpty() }?.let {
        it to DateLine("${it.label}: ${text.substring(day.range)} $time")
    }
}

/** What may stand between a phrase and its day. */
private val LEADS_TO_A_DAY = setOf("", "on", "am", "le", "il")
private val NEW = wholeWords(listOf("new", "neue[rsn]?", "neu", "nouveau", "nouvelle", "nuov[oa]"))
private val MORE_DAYS = Regex(""" ?(?:,|and|und|et|e|&) ?\d{1,2}(?![\d.:h/])""")
private val OPENS_WITH_TIME = Regex("""^\d{1,2}(?::\d\d|h\d\d| ?uhr)""")
