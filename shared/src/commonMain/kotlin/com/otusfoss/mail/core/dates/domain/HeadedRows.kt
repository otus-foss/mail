package com.otusfoss.mail.core.dates.domain

import kotlinx.datetime.LocalDate

/*
 * A table's row of headings over its rows of values. Where the cells are known, the value under a
 * heading is the one in its column. Where they are not, as when a mail's text joins them by one
 * space, the dates of a row are read under the headings of dates in their order.
 */

/** What the rows under the headings at [index] say, each date as a "label: value" line of its own. */
internal fun headedRows(
    lines: List<DateLine>,
    index: Int,
    context: SourceContext,
): List<Mention> {
    val headings = lines[index]
    // Each way of reading the rows stops where the table ends.
    val rows = (index + 1..lines.lastIndex).asSequence().map(lines::get)
    // Headings are only worth reading over rows with a day in them.
    if (!headings.isRowOfHeadings() || rows.take(MOST_TABLE_ROWS).all { it.dates.isEmpty() }) return emptyList()
    val values = if (headings.cells.size > 1) headings.byPlace(rows) else headings.inOrder(rows)
    return values
        .toList()
        .flatMap { (column, value) -> value.read(column, context.under(headings)) }
        .filter { it.kind != DateKind.Due || context.words.asksSomething }
        .ofOneKind(context.arrived, headings.headsSessions())
}

private fun DateLine.inOrder(rows: Sequence<DateLine>): Sequence<Pair<DateColumn, DateLine>> {
    val columns = dateColumns()
    if (columns.isEmpty()) return emptySequence()
    return rows
        .takeWhile { it.isRowOfValues() }
        .filterNot { it.isSettledRow() }
        .flatMap { it.under(columns) }
}

/** The headings of dates on this line, in their order. */
private fun DateLine.dateColumns(): List<DateColumn> {
    val places = folded.headingsOfDates()
    val columns = places.map { column(text.substring(it), folded.substring(it)) }
    // One heading with nothing beside it is a label over its value, which is read as one.
    val alone = places.size == 1 && folded.trim().length == places.single().count()
    return columns.takeUnless { alone || columns.all { it.silent } }.orEmpty()
}

private fun DateLine.isRowOfHeadings(): Boolean =
    dates.isEmpty() &&
        text.length <= LONGEST_HEADINGS &&
        text.first().isUpperCase() &&
        text.last() !in ENDS_A_SENTENCE &&
        text.count { it == ' ' } < MOST_HEADING_WORDS &&
        text.none { it.isDigit() }

private fun DateLine.isRowOfValues(): Boolean =
    dates.isNotEmpty() && text.length <= LONGEST_ROW && text.last() !in ENDS_A_SENTENCE

/**
 * Each date of this row with the heading it stands under, as a line that says both. With one date
 * under more headings, only a trip's headings can say whose it is beside a plain "Date".
 */
private fun DateLine.under(columns: List<DateColumn>): List<Pair<DateColumn, DateLine>> {
    if (dates.size == columns.size) return columns.mapIndexed { place, column -> column to cell(column, place) }
    val told = columns.filterNot { it.silent }
    val clear = dates.size == 1 && (told.size == columns.size || told.all { it.travels })
    return if (clear) told.map { it to cell(it, 0) } else emptyList()
}

/** The heading over the date at [place], and what the row says from that date to the next. */
private fun DateLine.cell(
    column: DateColumn,
    place: Int,
): DateLine {
    val until = dates.getOrNull(place + 1)?.range?.first ?: text.length
    return DateLine("${column.label}: ${text.substring(dates[place].range.first, until).trim()}")
}

private fun DateLine.read(
    column: DateColumn,
    context: SourceContext,
): List<Mention> =
    if (column.silent || dates.isEmpty()) {
        emptyList()
    } else {
        mentionsOf(0, cuesBefore().filter { it.range.last < column.label.length }, emptyList(), context)
    }

/**
 * Rows of one kind: of bills, renewals and the [sessions] of a course the earliest day that is not
 * past speaks.
 */
private fun List<Mention>.ofOneKind(
    arrived: LocalDate,
    sessions: Boolean,
): List<Mention> =
    when {
        map { it.kind }.distinct().size > 1 -> {
            emptyList()
        }

        firstOrNull()?.kind == DateKind.Event && !sessions -> {
            this
        }

        else -> {
            earliestAhead(arrived)
        }
    }

/** Of the rows of one table the earliest day that is not past speaks. */
internal fun List<Mention>.earliestAhead(arrived: LocalDate): List<Mention> =
    filter { mention -> mention.days.any { it >= arrived } }
        .map { Mention(it.kind, it.days, it.time, it.words, earliest = true) }

private const val ENDS_A_SENTENCE = ".!?:"
private const val LONGEST_HEADINGS = 100
private const val MOST_HEADING_WORDS = 16

/** A table's rows past its headings, as far as they are read. */
internal const val MOST_TABLE_ROWS = 8
internal const val LONGEST_ROW = 160
