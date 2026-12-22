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
        val before = ends.firstFrom(range.first + 1)
        val start = maxOf(ends.getOrElse(before - 1) { 0 }, range.first - REACH, 0)
        val next = ends.getOrElse(ends.firstFrom(range.last + 1)) { text.length }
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
 * What the finder reads of a source: its first [MAX_CHARS] characters, or fewer when [most] says so,
 * without a line the cut may have broken.
 */
internal fun String.partRead(most: Int = MAX_CHARS): String {
    val limit = minOf(most, MAX_CHARS)
    return if (length > limit) take(limit).substringBeforeLast('\n', "") else this
}

/** The lines of a source. One with more than [MAX_DATES] dates is a table or a calendar and gives nothing. */
internal fun dateLines(source: String): List<DateLine> {
    val lines =
        source
            .partRead()
            .plainLines(MAX_CHARS)
            .unwrapped(::brokenBeforeDate)
            .map(::DateLine)
    return lines.takeIf { found -> found.sumOf { it.dates.size } <= MAX_DATES }.orEmpty()
}

/**
 * Whether [line] is a sentence broken right before the date that opens [next]: "… bis zum" over
 * "1. Februar". A short line was not wrapped, and a number after the date makes [next] a table's row.
 */
private fun brokenBeforeDate(
    line: String,
    next: String,
): Boolean =
    line.length >= WRAPPED_WIDTH &&
        LEADS_ON.containsMatchIn(line.takeLast(LONGEST_LEAD).folded()) &&
        line.count { it == ' ' } >= SENTENCE_SPACES &&
        endsInWords(next.folded(), writtenDates(next, next.folded()))

/** Whether the one date of [folded] opens it and only words or the sentence's end follow. */
private fun endsInWords(
    folded: String,
    dates: List<WrittenDate>,
): Boolean {
    val date = dates.singleOrNull()?.takeIf { it.range.first == 0 } ?: return false
    return AFTER_A_WRAPPED_DATE.matchesAt(folded, date.range.last + 1)
}

/** The index of the first of these sorted places at or after [place]. */
private fun List<Int>.firstFrom(place: Int): Int = binarySearch(place).let { if (it < 0) -it - 1 else it }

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
private const val LONGEST_LEAD = 20
private const val SENTENCE_SPACES = 3
private const val WRAPPED_WIDTH = 50

/** The words a date follows, at the end of a line. */
private val LEADS_ON =
    Regex("""(?<![\p{L}])(?:bis|zum|am|by|on|before|until|le|au|il|entro|per|pour|fallig|zahlbar|due)$""")

private val AFTER_A_WRAPPED_DATE = Regex("""$|[.,;!?](?![ ]?\d)| (?![\d€$£]|chf|eur|usd|gbp|fr\.)""")

private val SENTENCE_MARK = Regex("""[.!?](?= )""")
private val ABBREVIATIONS =
    setOf("dr", "prof", "mr", "mrs", "ms", "st", "hr", "fr", "nr", "no", "mme", "mlle", "sig", "dott", "ing") +
        setOf("inkl", "zzgl", "ca", "bzw", "ggf", "vgl", "tel", "art", "std", "min", "ref", "str", "chf")
