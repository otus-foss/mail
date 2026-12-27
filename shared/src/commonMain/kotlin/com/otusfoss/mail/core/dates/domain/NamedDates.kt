package com.otusfoss.mail.core.dates.domain

import com.otusfoss.mail.core.messages.domain.MESSAGE_MONTHS
import com.otusfoss.mail.core.text.folded
import com.otusfoss.mail.core.text.wordsBefore

/** The dates written with a month's name: "29. Januar 2027", "29-Jan-2027", "January 29th". */
internal fun namedDates(
    line: String,
    folded: String,
): List<WrittenDate> =
    DAY_MONTH.findAll(folded).mapNotNull { dayFirst(line, folded, it) }.toList() +
        MONTH_DAY.findAll(folded).mapNotNull { monthFirst(folded, it) }

/**
 * "May" as a verb. Behind "for", "in" or "your" it is the month, as in "your May invoice", unless a
 * verb follows, and before a number it always is.
 */
internal const val MAY_VERB =
    """(?:may(?= (?:be|have|not|need|also|only)(?![\p{L}]))|(?<!(?:for|in|of|your|the|our|since|until|till|from|""" +
        """by|during|last|next|early|late|mid|\d|\d(?:st|nd|rd|th)) )may(?! ?\d))"""

/** Whether [word] of folded text names a month. */
internal fun isMonth(word: String): Boolean = word in MONTH_NUMBERS

/** The months folded [text] writes out. A name of three letters may be another word, as "may" is. */
internal fun monthsIn(text: String): List<Int> =
    MONTH_NAME
        .findAll(text)
        .mapNotNull { MONTH_NUMBERS[it.value] }
        .toList()

private fun dayFirst(
    line: String,
    folded: String,
    match: MatchResult,
): WrittenDate? {
    val (day, name, dot) = match.destructured
    val year = match.groupValues.last()
    val month = MONTH_NUMBERS[name] ?: return null
    val goesOn = name.length <= SHORT_NAME && continues(line, match.range.last)
    val end = if (year.isEmpty() && dot.isNotEmpty() && !goesOn) match.range.last - 1 else match.range.last
    // "June 11 | July 5, 2027" in two cells holds no 11 July.
    val unread = listOf(SHORT_YEAR, NO_YEAR, ITS_OWN_DAY)
    val open = year.isEmpty() && unread.any { it.matchesAt(folded, end + 1) }
    return writtenDate(match.range.first..end, listOf(Reading(year.toIntOrNull(), month, day.toInt())))
        ?.takeUnless { open }
}

/** Whether the dot at [dot] only shortens a month's name, "29. Jan. um 14 Uhr", and ends no sentence. */
private fun continues(
    line: String,
    dot: Int,
): Boolean = line.getOrNull(dot + 2)?.let { !it.isUpperCase() } == true

private fun monthFirst(
    folded: String,
    match: MatchResult,
): WrittenDate? {
    val (name, day, year) = match.destructured
    val month = MONTH_NUMBERS[name] ?: return null
    val after = match.range.last + 1
    val unread = listOf(SHORT_YEAR, TIME_UNIT, NO_YEAR)
    val open = year.isEmpty() && unread.any { it.matchesAt(folded, after) } && !startsADayList(folded, after)
    // "mar 29 gennaio" is a Tuesday before a date, and "Miete Januar 29. Januar 2027" January's rent.
    val beforeMonth = NEXT_WORD.matchAt(folded, after)?.let { isMonth(it.groupValues[1]) } == true
    // "29 January 27" is a day in 2027 at most, never 27 January. A full year settles it.
    val head = folded.wordsBefore(match.range.first, DAY_BEFORE_WIDTH)
    return writtenDate(match.range, listOf(Reading(year.toIntOrNull(), month, day.toInt())))
        ?.takeUnless {
            open || beforeMonth || (year.isEmpty() && (DAY_BEFORE.containsMatchIn(head) || counts(folded, name, after)))
        }
}

/** "set 30 days after activation" counts days: "set" is also how September is cut short. */
private fun counts(
    folded: String,
    name: String,
    after: Int,
): Boolean = name.length == SHORTEST_NAME && name !in FULL_NAMES && DURATION.matchesAt(folded, after)

internal val MONTH_NUMBERS: Map<String, Int> =
    MESSAGE_MONTHS
        .flatMapIndexed { index, names -> names.map { it.folded() to index + 1 } }
        .toMap()

private val MONTH_NAME = Regex("""(?<![\p{L}])\p{L}{4,}""")

private const val SHORT_NAME = 4
private const val SHORTEST_NAME = 3
private val FULL_NAMES = setOf("may", "mai")
private val DURATION =
    Regex(""" (?:days?|weeks?|months?|tagen?|wochen|monaten?|jours?|semaines|giorni|settimane)(?![\p{L}])""")
private const val DAY_BEFORE_WIDTH = 8

private val DAY_MONTH =
    Regex(
        """(?<![\p{L}\p{N}])(\d{1,2})(?:st|nd|rd|th|er|°|º|\.)?[ -]?(?:of |de |d')?(\p{L}{3,12})(?![\p{L}])""" +
            """(\.?)(?:,?[ -]?(?:de )?((?:19|20)\d\d)(?!\d))?""",
    )
private val MONTH_DAY =
    Regex("""(?<![\p{L}\p{N}])(\p{L}{3,12})\.? (\d{1,2})(?:st|nd|rd|th)?(?![\d\p{L}:])(?:,? ?((?:19|20)\d\d)(?!\d))?""")

/**
 * A two-digit number that could be the year, "29 Jan 27", rather than a time, "29 Jan 14:00". Behind a
 * comma a bare one is none when a word follows, as in "3 October, 10 till 1" and "15 juin, 36 euros".
 */
private val SHORT_YEAR =
    Regex("""(?:,(?![ -]\d\d\.? ?\p{L}))?[ -]'?\d\d(?![\d:h]|\.\d| ?(?:uhr|h\b|am\b|pm\b))""")

/** A long number where the year stands that is none, "3 March 9999", and no time such as "1400 hrs". */
private val NO_YEAR =
    Regex(
        """,?[ -]?(?:de )?(?!(?:19|20)\d\d(?!\d))\d{4,}""" +
            """(?![\d:]| ?(?:h\b|hrs|hours|uhr)| ?(?:-|to) ?\d{4})""",
    )

/** A day and a year after a month, which make the month theirs. */
private val ITS_OWN_DAY = Regex("""\.? \d{1,2}(?:st|nd|rd|th)?,? (?:19|20)\d\d(?!\d)""")

/** What makes the number after a month an hour, not a day: "May 2 pm". */
private val TIME_UNIT = Regex("""\.\d| ?(?:uhr|pm)(?![\p{L}])""")
private val DAY_BEFORE = Regex("""(?<![\p{L}\p{N}.:])\d{1,2}(?:st|nd|rd|th|er|°|º|\.)?[ -]?(?:of |de )?$""")
private val NEXT_WORD = Regex("""(?: |[.°º] (?=\p{L}{3,12} (?:19|20)\d\d(?!\d)))(\p{L}{3,12})""")
