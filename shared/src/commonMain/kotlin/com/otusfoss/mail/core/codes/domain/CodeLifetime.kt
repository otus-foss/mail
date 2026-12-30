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
 * about the code, or when the mail names two different lifetimes, whatever they belong to: a code
 * shown as expired while it still works is worse than one with no time.
 */
internal fun codeLifetime(texts: List<String>): Duration? {
    val stated = texts.flatMap(::stated)
    return stated
        .map { it.time }
        .distinct()
        .singleOrNull()
        ?.takeIf { stated.any { it.ofCode } }
}

/** A lifetime a mail states, and whether it can be the code's. */
private class Stated(
    val time: Duration,
    val ofCode: Boolean,
)

/** The lifetimes one source states, each sentence read knowing whether the one above is about a code. */
private fun stated(text: String): List<Stated> {
    // Nothing above means the subject line, which a mail with a code is about.
    var aboutCode = true
    return codeLines(text.unwrapped())
        .map { it.text }
        .flatMap { line -> SENTENCE_BREAK.split(UNIT_DOT.replace(line.folded(), "$1")) }
        .flatMap { sentence ->
            val words = words(sentence)
            val found = lifetimes(sentence, words, aboutCode)
            // A line of digits alone, such as the code itself, leaves what was spoken of. So does "do
            // not share it", which stands between a code and how long it works.
            if (words.isNotEmpty() && !warnsOnly(sentence)) aboutCode = leavesTheCodeSpokenOf(sentence, words)
            found
        }
}

/** The lifetimes a folded [sentence] states, after words that were [aboutCode] or not. */
private fun lifetimes(
    sentence: String,
    words: List<Word>,
    aboutCode: Boolean,
): List<Stated> {
    val times = times(sentence).filter { it.time in SHORTEST..LONGEST }
    if (times.isEmpty()) return emptyList()
    val mayWait = !TROUBLE.containsMatchIn(sentence) && (words.any { it.command } || WORKS.containsMatchIn(sentence))
    val somethingElse = namesSomethingElse(sentence)
    val namesCode = aboutCode || words.any { it.namesLifetimeCode() }
    return times.mapNotNull { time ->
        subjectOf(sentence, time.range, mayWait)?.let { head ->
            // The subject stands near its lifetime, and reading a long line again for each is not linear.
            val subject = CODE_COMPOUNDS.replace(head.takeLast(HEAD_LIMIT), "code")
            Stated(time.time, ofCode = !somethingElse && speaksOfCode(subject, namesCode))
        }
    }
}

private fun namesSomethingElse(sentence: String): Boolean =
    SOMETHING_ELSE.containsMatchIn(CODE_COMPOUNDS.replace(sentence, " "))

/**
 * The words that hold what the time at [amount] is the lifetime of: those before "valid for" and its
 * kin, or what "you have … to enter" asks for. Null when nothing says the time is a lifetime.
 */
private fun subjectOf(
    sentence: String,
    amount: IntRange,
    mayWait: Boolean,
): String? {
    val from = maxOf(0, amount.first - PHRASE_WINDOW)
    val before = sentence.substring(from, amount.first)
    val phrase = SPECIFIC.find(before) ?: GENERIC.find(before).takeIf { mayWait }
    return when {
        phrase != null -> sentence.substring(0, from + phrase.range.first)
        WORKS_AFTER.matchesAt(sentence, amount.last + 1) -> sentence.substring(0, amount.first)
        YOU_HAVE.containsMatchIn(before) -> TO_ENTER.matchAt(sentence, amount.last + 1)?.groupValues?.get(1)
        else -> null
    }
}

/** A time at [range] of a sentence, such as "1 hour and 30 minutes". */
private class Time(
    val range: IntRange,
    val time: Duration,
    val inHours: Boolean,
)

private fun times(sentence: String): List<Time> =
    buildList {
        AMOUNT.findAll(sentence).mapNotNull(::timeOf).forEach { next ->
            val last = lastOrNull()
            if (last != null && last.goesOn(next, sentence)) {
                this[lastIndex] = Time(last.range.first..next.range.last, last.time + next.time, inHours = false)
            } else {
                add(next)
            }
        }
    }

/** Whether [next] are the minutes that belong to these hours. */
private fun Time.goesOn(
    next: Time,
    sentence: String,
): Boolean =
    inHours &&
        !next.inHours &&
        next.time < 1.hours &&
        AND.matches(sentence.substring(range.last + 1, next.range.first))

private fun timeOf(amount: MatchResult): Time? {
    val (written, unit) = amount.destructured
    val number = written.trimEnd(' ', '-', '\'').let { NUMBER_WORDS[it] ?: it.toIntOrNull() } ?: return null
    val time =
        when (unit) {
            in MINUTE_WORDS -> number.minutes
            in HOUR_WORDS -> number.hours
            else -> number.days
        }
    return Time(amount.range, time, unit in HOUR_WORDS)
}

private val SHORTEST = 1.minutes
private val LONGEST = 7.days
private const val PHRASE_WINDOW = 60
private const val HEAD_LIMIT = 120

private val SENTENCE_BREAK = Regex("""[.!?] """)
private val AND = Regex(""" ?(?:and |und |et |e |y |en |, )?""")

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
    Regex("""(?:${wholeWords(phrases).pattern}) ?:? ?(?:(?:${FILLERS.joinToString("|")}) ){0,3}$""")

private val SPECIFIC = beforeTime(RUNS_FOR)
private val GENERIC = beforeTime(WITHIN)

/** "You have 10 minutes to enter it", whose subject is what is to be entered. */
private val YOU_HAVE = beforeTime(listOf("you have"))
private val TO_ENTER = Regex(""" to (?:enter|use|type) (it|(?:the|this|your) (?:code|pin))(?![\p{L}])""")

/** "10 Minuten gültig", "10 minuten lang geldig". */
private val WORKS_AFTER = Regex("""[ -]?(?:lang )?(?:gultig|gueltig|geldig)(?![\p{L}])""")

private val WORKS = wholeWords(SAYS_IT_WORKS)
private val TROUBLE = Regex(wholeWords(TROUBLE_WORDS).pattern + """|n't""")
private val SOMETHING_ELSE = wholeWords(OWN_LIFETIMES)
private val CODE_COMPOUNDS = wholeWords(CODE_NAMES)
