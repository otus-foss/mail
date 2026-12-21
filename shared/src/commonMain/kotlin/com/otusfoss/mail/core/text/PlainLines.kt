package com.otusfoss.mail.core.text

/**
 * The lines with something on them in this text's first [maxChars] characters, as a finder of codes
 * or dates reads them: any script's digits read as 0 to 9, every space and dash is a plain one, runs
 * of spaces are one, and invisible characters and links go.
 */
internal fun String.plainLines(maxChars: Int): List<String> =
    URL
        .replace(take(maxChars), " ")
        .map(::plainChar)
        .joinToString("")
        .lines()
        .map { SPACES.replace(it, " ").trim() }
        .filter { it.isNotEmpty() }

private fun plainChar(char: Char): String =
    when {
        char in '0'..'9' -> char.toString()
        char.isDigit() -> char.digitToIntOrNull()?.toString() ?: ""
        char in INVISIBLE -> ""
        char == '\n' -> "\n"
        char.isWhitespace() -> " "
        char in DASHES -> "-"
        char == '\uFF1A' -> ":"
        else -> char.toString()
    }

private val URL = Regex("""(?:https?://|www\.)\S+""", RegexOption.IGNORE_CASE)
private val SPACES = Regex(""" {2,}""")

private const val INVISIBLE = "\u00AD\u200B\u200C\u200D\u2060\u2061\u2062\u2063\u2064\uFEFF"
private const val DASHES = "\u2010\u2011\u2012\u2013\u2014\u2015\u2212\uFE63\uFF0D"
