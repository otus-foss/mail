package com.otusfoss.mail.core.dates.domain

import com.otusfoss.mail.core.text.folded
import com.otusfoss.mail.core.text.plainRows

/**
 * One line of a mail with its written [dates] and where its sentences end. A table's row, and a line
 * set out in columns, also has [cells]: where each one stands in the [text], empty ones included.
 */
internal class DateLine(
    val text: String,
    val cells: List<IntRange> = listOf(text.indices),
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

    /** The one of [sentences] that holds [range], however long it is. */
    fun wholeSentence(range: IntRange): String {
        val start = ends.getOrElse(ends.firstFrom(range.first + 1) - 1) { 0 }
        return folded.substring(start, ends.getOrElse(ends.firstFrom(range.last + 1)) { text.length }).trim()
    }

    private val said by lazy {
        (listOf(0) + ends + text.length)
            .zipWithNext { start, end -> folded.substring(start, end).trim() }
            .filter { it.isNotEmpty() }
    }

    /** The folded words of each sentence on the line. */
    fun sentences(): List<String> = said
}

/**
 * Each sentence of these lines once, where it first stands, for the rules that only ask whether
 * any sentence says a thing. A long mail that repeats itself is not judged again and again.
 */
internal fun List<DateLine>.distinctSentences(): List<String> = distinct().flatMap { it.sentences() }.distinct()

/**
 * What the finder reads of a source: its first [MAX_CHARS] characters, or fewer when [most] says so,
 * without a line the cut may have broken.
 */
internal fun String.partRead(most: Int = MAX_CHARS): String {
    val limit = minOf(most, MAX_CHARS)
    return if (length > limit) take(limit).substringBeforeLast('\n', "") else this
}

/**
 * The lines of a source. One with more than [MAX_DATES] dates is a table or a calendar and gives
 * nothing. A line that stands many times is read once, and is the same [DateLine] each time.
 */
internal fun dateLines(source: String): List<DateLine> {
    val readOnce = mutableMapOf<Pair<String, List<IntRange>>, DateLine>()
    val lines =
        source
            .partRead()
            .plainRows(MAX_CHARS)
            // A line ruled under headings would end their table before its first row.
            .filterNot { row -> row.text.length >= SHORTEST_RULE && row.text.all { it in RULE_MARKS } }
            .map { row -> readOnce.getOrPut(row.text to row.cells) { DateLine(row.text, row.cells) } }
    return lines.takeIf { found -> found.sumOf { it.dates.size } <= MAX_DATES }.orEmpty()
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
    val next = text.getOrNull(dot + 2)
    if (found >= 0) return dot == dates[found].range.last && next?.isUpperCase() == true
    var start = dot
    while (start > 0 && dot - start <= LONGEST_ABBREVIATION && folded[start - 1].isLetter()) start--
    val word = folded.substring(start, dot)
    // "Am 28. geht es nicht": the dot of a number, with the sentence going on.
    val counts = dot > 0 && folded[dot - 1].isDigit() && next?.isLowerCase() == true
    return !counts && (word.length != 1 || isAnHour(folded, start, next)) && word !in ABBREVIATIONS
}

/** "à 10h. Votre": the "h" behind a number is an hour and no initial, so the sentence ends there. */
private fun isAnHour(
    folded: String,
    start: Int,
    next: Char?,
): Boolean =
    folded.startsWith("h.", start) && folded.getOrNull(start - 1)?.isDigit() == true && next?.isUpperCase() == true

private const val MAX_CHARS = 64_000
private const val MAX_DATES = 100
private const val REACH = 400
private const val LONGEST_ABBREVIATION = 6
private const val SHORTEST_RULE = 3
private const val RULE_MARKS = "-=_* "

private val SENTENCE_MARK = Regex("""[.!?](?= )""")
private val ABBREVIATIONS =
    setOf("dr", "prof", "mr", "mrs", "ms", "st", "hr", "fr", "nr", "no", "mme", "mlle", "sig", "dott", "ing") +
        setOf(
            "inkl",
            "zzgl",
            "ca",
            "bzw",
            "ggf",
            "vgl",
            "tel",
            "art",
            "std",
            "min",
            "ref",
            "str",
            "chf",
            "mag",
            "med",
            "dipl",
        )
