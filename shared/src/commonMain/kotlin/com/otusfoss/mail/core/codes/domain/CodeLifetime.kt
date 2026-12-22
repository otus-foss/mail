package com.otusfoss.mail.core.codes.domain

import com.otusfoss.mail.core.text.folded
import com.otusfoss.mail.core.text.unwrapped
import com.otusfoss.mail.core.text.wholeWords
import kotlin.time.Duration
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes

/**
 * How long [sources] say a code works, from one minute to seven days. Null when they say nothing
 * or two different times.
 */
internal fun codeLifetime(sources: List<List<CodeLine>>): Duration? =
    sources
        .flatMap { lines -> lines.map { it.text }.unwrapped() }
        .flatMap { line -> SENTENCE_BREAK.split(UNIT_DOT.replace(line.folded(), "$1")) }
        .flatMap(::lifetimes)
        .distinct()
        .singleOrNull()

/** The times a folded [sentence] says a code works. */
private fun lifetimes(sentence: String): List<Duration> {
    val amounts = AMOUNT.findAll(sentence).toList()
    if (amounts.isEmpty()) return emptyList()
    val words = words(sentence)
    val namesCode = words.any { it.names || it.text == "codice" }
    val aboutCode = namesCode || !OTHER.containsMatchIn(sentence)
    val mayWait = !ARRIVAL.containsMatchIn(sentence) && (namesCode || words.any { it.command })
    return amounts
        .filter { aboutCode && saysHowLong(sentence, it.range, mayWait) }
        .mapNotNull(::duration)
        .filter { it in SHORTEST..LONGEST }
}

/** Whether what stands around the time at [amount] says that it is how long a code works. */
private fun saysHowLong(
    sentence: String,
    amount: IntRange,
    mayWait: Boolean,
): Boolean {
    val before = sentence.substring(maxOf(0, amount.first - PHRASE_WINDOW), amount.first)
    return SPECIFIC.containsMatchIn(before) ||
        WORKS_AFTER.matchesAt(sentence, amount.last + 1) ||
        (mayWait && GENERIC.containsMatchIn(before))
}

private fun duration(amount: MatchResult): Duration? {
    val (written, unit) = amount.destructured
    val number = written.trimEnd(' ', '-', '\'').let { NUMBER_WORDS[it] ?: it.toIntOrNull() } ?: return null
    return when (unit) {
        in MINUTE_WORDS -> number.minutes
        in HOUR_WORDS -> number.hours
        else -> number.days
    }
}

private val SHORTEST = 1.minutes
private val LONGEST = 7.days
private const val PHRASE_WINDOW = 60

private val SENTENCE_BREAK = Regex("""[.!?] """)

/** The dot of a shortened unit, which ends no sentence: "10 Min. gültig". */
private val UNIT_DOT = Regex("""\b(min|mins|std|hr|hrs)\.""")

/** A number in digits or words with its unit, also "10 (ten) minutes" and "un'ora". */
private val AMOUNT =
    Regex(
        """(?<![\p{L}\p{N}.,:])""" +
            """(\d{1,4}[ -]?|(?:${NUMBER_WORDS.keys.sortedByDescending { it.length }.joinToString("|")})[ -]|un')""" +
            """(?:\([\p{L}\p{N} -]{1,20}\) ?)?""" +
            """(${(MINUTE_WORDS + HOUR_WORDS + DAY_WORDS).sortedByDescending { it.length }.joinToString("|")})""" +
            """(?![\p{L}\p{N}])""",
    )

private fun beforeTime(phrases: List<String>): Regex =
    Regex("""(?:${wholeWords(phrases).pattern}):? ?(?:(?:${FILLERS.joinToString("|")}) ){0,3}$""")

private val SPECIFIC = beforeTime(RUNS_FOR)
private val GENERIC = beforeTime(WITHIN)

/** "10 Minuten gültig", "10 minuten lang geldig". */
private val WORKS_AFTER = Regex("""[ -]?(?:lang )?(?:gultig|gueltig|geldig)(?![\p{L}])""")

private val ARRIVAL = wholeWords(ARRIVES)
private val OTHER = wholeWords(OTHER_THINGS)
