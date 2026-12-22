package com.otusfoss.mail.core.dates.domain

import com.otusfoss.mail.core.text.folded
import com.otusfoss.mail.core.text.plainLines
import com.otusfoss.mail.core.text.unwrapped

/** One line of a mail with its written [dates] and where its sentences end. */
internal class DateLine(
    val text: String,
) {
    val folded = text.folded()
    val dates = writtenDates(text, folded)
    private val ends = sentenceEnds(text, folded, dates)

    /** Where the sentence around [range] stands, as far as a sentence can reach. */
    fun sentence(range: IntRange): IntRange {
        val after = ends.binarySearch(range.first).let { if (it < 0) -it - 1 else it + 1 }
        val start = maxOf(ends.getOrElse(after - 1) { 0 }, range.first - REACH, 0)
        val next = ends.drop(after).firstOrNull { it > range.last } ?: text.length
        return start until minOf(next, range.last + REACH, text.length)
    }

    /** The folded words of the sentence around [range]. */
    fun sentenceText(range: IntRange): String = folded.substring(sentence(range))

    /** The folded words of each sentence on the line. */
    fun sentences(): List<String> =
        (listOf(0) + ends + text.length)
            .zipWithNext { start, end -> folded.substring(start, end).trim() }
            .filter { it.isNotEmpty() }
}

/**
 * The lines of a source, from its first [MAX_CHARS] characters; a line the cut may have broken is
 * left out. A source with more than [MAX_DATES] dates is a table or a calendar and gives nothing.
 */
internal fun dateLines(source: String): List<DateLine> {
    val whole = if (source.length > MAX_CHARS) source.take(MAX_CHARS).substringBeforeLast('\n', "") else source
    val lines =
        whole
            .plainLines(MAX_CHARS)
            .unwrapped()
            .map(::DateLine)
    return lines.takeIf { found -> found.sumOf { it.dates.size } <= MAX_DATES }.orEmpty()
}

/** The places after each dot, exclamation or question mark that ends a sentence. */
private fun sentenceEnds(
    text: String,
    folded: String,
    dates: List<WrittenDate>,
): List<Int> =
    SENTENCE_MARK
        .findAll(folded)
        .map { it.range.first }
        .filter { folded[it] != '.' || endsSentence(text, folded, dates, it) }
        .map { it + 1 }
        .toList()

/** Whether the dot at [dot] ends a sentence, and not a date, an abbreviation or an initial. */
private fun endsSentence(
    text: String,
    folded: String,
    dates: List<WrittenDate>,
    dot: Int,
): Boolean {
    val found =
        dates.binarySearch {
            if (it.range.last < dot) {
                -1
            } else if (it.range.first > dot) {
                1
            } else {
                0
            }
        }
    if (found >= 0) return dot == dates[found].range.last && text.getOrNull(dot + 2)?.isUpperCase() == true
    var start = dot
    while (start > 0 && dot - start <= LONGEST_ABBREVIATION && folded[start - 1].isLetter()) start--
    val word = folded.substring(start, dot)
    return word.length != 1 && word !in ABBREVIATIONS
}

private const val MAX_CHARS = 64_000
private const val MAX_DATES = 100
private const val REACH = 400
private const val LONGEST_ABBREVIATION = 6

private val SENTENCE_MARK = Regex("""[.!?](?= )""")
private val ABBREVIATIONS =
    setOf("dr", "prof", "mr", "mrs", "ms", "st", "hr", "fr", "nr", "no", "mme", "mlle", "sig", "dott", "ing") +
        setOf("inkl", "zzgl", "ca", "bzw", "ggf", "vgl", "tel", "art", "std", "min", "ref", "str", "chf")
