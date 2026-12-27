package com.otusfoss.mail.core.text

import com.otusfoss.mail.core.messages.domain.BIDI_CONTROLS

/**
 * The lines with something on them in this text's first [maxChars] characters, as a finder of codes or
 * dates reads them: any script's digits read as 0 to 9, every space and dash is a plain one, runs of
 * spaces are one, an accent typed apart joins its letter, and invisible characters, direction
 * characters and links go. A line longer than [MAX_LINE] comes in pieces, since Android's regular
 * expressions may copy their input each time.
 */
internal fun String.plainLines(maxChars: Int): List<String> = plainRows(maxChars).map { it.text }

/** As [plainLines], with the cells a tab or a run of spaces set apart. */
internal fun String.plainRows(maxChars: Int): List<PlainRow> {
    // A line that stands many times is cut into its cells once.
    val cutOnce = mutableMapOf<String, List<PlainRow>>()
    return URL
        // A stand-in that is no space, so that a link taken out ends no cell.
        .replace(take(maxChars), LINK)
        .plainCharactersAndTabs()
        .composed()
        .lines()
        .flatMap { line -> cutOnce.getOrPut(line) { line.rows() } }
        .filter { it.text.isNotEmpty() }
}

/**
 * This text's characters as [plainLines] reads them, each with the index it has here, so that what a
 * finder found can be found again in the sender's own words.
 */
internal fun String.plainCharacters(): List<IndexedValue<Char>> {
    val read = withIndex().mapNotNull { (index, char) -> plainChar(char)?.let { IndexedValue(index, it) } }
    return read.filterIndexed { at, char -> char.value != ' ' || read.getOrNull(at - 1)?.value != ' ' }
}

/** This line in pieces of at most [MAX_LINE] characters, cut at a space where it has one. */
private fun String.pieces(): List<String> {
    if (length <= MAX_LINE) return listOf(this)
    val pieces = mutableListOf<String>()
    var start = 0
    while (length - start > MAX_LINE) {
        val space = substring(start, start + MAX_LINE + 1).lastIndexOf(' ')
        val end = start + if (space > 0) space else MAX_LINE
        pieces += substring(start, end)
        start = if (space > 0) end + 1 else end
    }
    pieces += substring(start)
    return pieces
}

private fun String.plainCharactersAndTabs(): String =
    buildString(length) {
        this@plainCharactersAndTabs.forEach { char ->
            if (char ==
                '\t'
            ) {
                append(char)
            } else {
                plainChar(char)?.let(::append)
            }
        }
    }

/** This line as one row of cells, or as rows of one cell each when it is too long to be a table's. */
private fun String.rows(): List<PlainRow> {
    val line = trim(' ')
    val cells = (if ('\t' in line || "  " in line) line.split(CELL_END) else listOf(line)).map { it.words() }
    val text = cells.filter { it.isNotEmpty() }.joinToString(" ")
    if (text.length > MAX_LINE) return text.pieces().map { PlainRow(it) }
    return listOf(plainRow(cells))
}

/** A row of these [cells] as its one text, each cell placed in it, the empty ones included. */
internal fun plainRow(cells: List<String>): PlainRow {
    var end = 0
    val places =
        cells.map { cell ->
            val start = if (cell.isEmpty() || end == 0) end else end + 1
            end = start + cell.length
            start until end
        }
    return PlainRow(cells.filter { it.isNotEmpty() }.joinToString(" "), places)
}

private fun String.words(): String = SPACES.replace(replace(LINK, " "), " ").trim()

/** How [plainLines] reads [char], or null when it is not read at all. */
private fun plainChar(char: Char): Char? =
    when {
        char in '0'..'9' -> char
        char.isDigit() -> char.digitToIntOrNull()?.digitToChar()
        char in INVISIBLE || char in BIDI_CONTROLS -> null
        char == '\n' -> char
        char.isWhitespace() -> ' '
        char in DASHES -> '-'
        char == '\uFF1A' -> ':'
        else -> char
    }

private val URL = Regex("""(?:https?://|www\.)\S+""", RegexOption.IGNORE_CASE)
private val SPACES = Regex(""" {2,}""")

/** Each tab ends a cell, and so does a run of spaces, unless a typist set it after a full stop. */
private val CELL_END = Regex(""" *\t *|(?<![.!?]) {2,}""")
private const val LINK = "\uFFFF"

internal const val MAX_LINE = 2_000

private const val INVISIBLE = "\u00AD\u200B\u200C\u200D\u2060\u2061\u2062\u2063\u2064\uFEFF"
private const val DASHES = "\u2010\u2011\u2012\u2013\u2014\u2015\u2212\uFE63\uFF0D"
