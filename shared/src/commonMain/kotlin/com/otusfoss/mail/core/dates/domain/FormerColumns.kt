package com.otusfoss.mail.core.dates.domain

import com.otusfoss.mail.core.text.plainRow
import com.otusfoss.mail.core.text.wholeWords

/*
 * A table that sets what was beside what is, as "Before" and "Now". The rows under those headings are
 * read without their former cell, so only the new day and time speak.
 */

internal fun List<DateLine>.withoutFormerColumns(): List<DateLine> {
    val read = toMutableList()
    indices.forEach { at ->
        val column = get(at).formerColumn() ?: return@forEach
        subList(at + 1, minOf(at + 1 + MOST_TABLE_ROWS, size))
            .takeWhile { it.cells.size == get(at).cells.size }
            .forEachIndexed { row, line -> read[at + 1 + row] = line.without(column) }
    }
    return read.filter { it.text.isNotEmpty() }
}

/** The column of what was, when this line heads one and a column of what is now. */
private fun DateLine.formerColumn(): Int? {
    if (cells.size < 2 || dates.isNotEmpty()) return null
    val names = cells.map { folded.substring(it).trim(' ', ':') }
    return names.indexOfFirst(FORMER::matches).takeIf { it >= 0 && names.any(CURRENT::matches) }
}

private fun DateLine.without(column: Int): DateLine {
    val row = plainRow(cells.filterIndexed { at, _ -> at != column }.map { text.substring(it) })
    return DateLine(row.text, row.cells)
}

private val FORMER =
    wholeWords(listOf("before", "previously", "bisher", "vorher", "avant", "précédemment", "prima", "precedente"))
private val CURRENT =
    wholeWords(listOf("now", "new", "neu", "jetzt", "maintenant", "désormais", "nouveau", "ora", "adesso", "nuovo"))
