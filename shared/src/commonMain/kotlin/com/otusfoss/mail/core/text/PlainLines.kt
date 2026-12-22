package com.otusfoss.mail.core.text

import com.otusfoss.mail.core.messages.domain.BIDI_CONTROLS

/**
 * The lines with something on them in this text's first [maxChars] characters, as a finder of codes
 * or dates reads them: any script's digits read as 0 to 9, every space and dash is a plain one, runs
 * of spaces are one, and invisible characters, direction characters and links go. A line longer than
 * [MAX_LINE] comes in pieces, since Android's regular expressions may copy their input each time.
 */
internal fun String.plainLines(maxChars: Int): List<String> =
    URL
        .replace(take(maxChars), " ")
        .plainCharactersOnly()
        .lines()
        .map { SPACES.replace(it, " ").trim() }
        .flatMap { it.pieces() }
        .filter { it.isNotEmpty() }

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

private fun String.plainCharactersOnly(): String =
    buildString(length) { this@plainCharactersOnly.forEach { char -> plainChar(char)?.let(::append) } }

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

private const val MAX_LINE = 2_000

private const val INVISIBLE = "\u00AD\u200B\u200C\u200D\u2060\u2061\u2062\u2063\u2064\uFEFF"
private const val DASHES = "\u2010\u2011\u2012\u2013\u2014\u2015\u2212\uFE63\uFF0D"
