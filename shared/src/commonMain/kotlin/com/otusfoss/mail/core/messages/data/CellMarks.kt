package com.otusfoss.mail.core.messages.data

import com.otusfoss.mail.core.text.htmlAttributes

/**
 * The tabs a table's row is owed. One is written only when text follows on the same line, so cells
 * that blocks set on lines of their own leave the lines as they are without marks.
 */
internal class CellMarks {
    private var owed = 0
    private var span = 0
    private var written = false

    /** Whether the last cell's text runs over more lines than one. */
    private var stacked = false

    /** The column the next cell opens in, and for how many rows each column is still covered. */
    private var column = 0
    private var covered = emptyMap<Int, Int>()

    fun open(attributes: String) {
        owed = minOf(owed + span + passCovered(), MOST_OWED)
        span = spanned(attributes, "colspan")
        val rows = spanned(attributes, "rowspan")
        if (rows > 1) covered = covered + (column until minOf(column + span, MOST_OWED)).associateWith { rows }
        column += span
    }

    /** Writes what is owed before the text of a cell, and tells whether it did. */
    fun beforeText(
        text: StringBuilder,
        onItsLine: Boolean,
    ): Boolean {
        if (owed == 0 && written && !onItsLine) stacked = true
        val apart = owed > 0 && stacked && onItsLine
        if (apart) text.append('\n')
        val mark = owed > 0 && !apart && (onItsLine || !written)
        if (owed > 0) stacked = false
        if (mark) repeat(owed) { text.append('\t') }
        owed = 0
        written = span > 0
        return mark || apart
    }

    /** The cells left empty at the end of a row count too, and those an earlier row covers. */
    fun endRow(
        text: StringBuilder,
        onItsLine: Boolean,
        tableEdge: Boolean,
    ) {
        if (column > 0) {
            val after = passCovered()
            if (written && onItsLine) repeat(owed + maxOf(span, 1) - 1 + after) { text.append('\t') }
            covered = covered.mapValues { it.value - 1 }.filterValues { it > 0 }
        }
        if (tableEdge) covered = emptyMap()
        column = 0
        owed = 0
        span = 0
        written = false
        stacked = false
    }

    /** Steps over the columns that a cell of an earlier row still covers, and counts them. */
    private fun passCovered(): Int {
        val from = column
        while (column in covered) column++
        return column - from
    }

    private fun spanned(
        attributes: String,
        name: String,
    ): Int {
        if (!attributes.contains(name, ignoreCase = true)) return 1
        val value = htmlAttributes(attributes).firstOrNull { it.first == name }?.second
        return value?.toIntOrNull()?.coerceIn(1, MOST_SPANNED) ?: 1
    }
}

/** More columns than a table of dates has, so hostile markup adds little. */
private const val MOST_SPANNED = 20
private const val MOST_OWED = 50
