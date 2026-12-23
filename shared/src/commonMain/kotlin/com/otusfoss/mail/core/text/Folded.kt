package com.otusfoss.mail.core.text

/**
 * This text in lowercase without accents or umlauts, so a word counts however a sender typed it,
 * and with a plain space for each tab, which marks where a table's cell ends. It is as long as the
 * text, so a place found in it is the same place in the text.
 */
internal fun String.folded(): String = CharArray(length) { plainLetter(this[it].lowercaseChar()) }.concatToString()

/**
 * A regex piece for one character of the same sentence: the dot of "9. März" ends none. Only
 * repeat it a bounded number of times.
 */
internal const val SAME_SENTENCE = """(?:[^.!?]|(?<=\d)\.)"""

/**
 * At most [most] characters before [place], from the start of a word: "casino" cut to "no" would
 * read as a denial.
 */
internal fun String.wordsBefore(
    place: Int,
    most: Int,
): String {
    val from = maxOf(0, place - most)
    return substring(from, place).let { if (cutsAWord(from)) it.dropWhile(Char::isLetter) else it }
}

/** At most [most] characters from [place] on, to the end of a word: "19 November" cut to "19 no" too. */
internal fun String.wordsAfter(
    place: Int,
    most: Int,
): String {
    val until = minOf(length, place + most)
    return substring(place, until).let { if (cutsAWord(until)) it.dropLastWhile(Char::isLetter) else it }
}

private fun String.cutsAWord(at: Int): Boolean = at in 1..<length && this[at - 1].isLetter() && this[at].isLetter()

/**
 * A pattern for any of [phrases] as whole words of [folded] text, the longest first. A phrase may
 * hold regex groups but no repetition of them. Its umlauts also match their two-letter spelling,
 * as in "faellig".
 */
internal fun wholeWords(phrases: List<String>): Regex = Regex("""$WORD_START(?:${alternatives(phrases)})$WORD_END""")

/**
 * As [wholeWords], but it matches the empty string before a phrase and holds the phrase in its
 * first group, so phrases that overlap are all found.
 */
internal fun overlappingWords(phrases: List<String>): Regex =
    Regex("""$WORD_START(?=((?:${alternatives(phrases)})$WORD_END))""")

/**
 * A pattern over [folded] text, written with umlauts where German has them. Each also matches its
 * two-letter spelling: "müssen" finds "müssen" and "muessen".
 */
internal fun foldedRegex(pattern: String): Regex = Regex(foldedPattern(pattern))

private fun alternatives(phrases: List<String>): String =
    phrases.sortedByDescending { it.length }.joinToString("|", transform = ::foldedPattern)

private fun foldedPattern(phrase: String): String =
    phrase
        .map { char ->
            when (char) {
                'ä' -> "(?:ae?)"
                'ö' -> "(?:oe?)"
                'ü' -> "(?:ue?)"
                else -> plainLetter(char).toString()
            }
        }.joinToString("")

private fun plainLetter(char: Char): Char {
    if (char == '\t') return ' '
    val accented = ACCENTED.indexOf(char)
    return if (accented < 0) char else PLAIN[accented]
}

private const val ACCENTED = "äáàâãëéèêïíìîöóòôõüúùûçñ’"
private const val PLAIN = "aaaaaeeeeiiiiooooouuuucn'"
private const val WORD_START = """(?<![\p{L}\p{N}])"""
private const val WORD_END = """(?![\p{L}\p{N}])"""
