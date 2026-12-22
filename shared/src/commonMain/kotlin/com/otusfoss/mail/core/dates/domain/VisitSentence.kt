package com.otusfoss.mail.core.dates.domain

import com.otusfoss.mail.core.text.folded
import com.otusfoss.mail.core.text.overlappingWords

/**
 * The bookings on this line whose sentence holds no surprise up to its date: an opening of confirming
 * or reminding, the booking, small words and names, the date. An unknown word gives nothing.
 */
internal fun DateLine.bookingCues(): List<Cue> =
    if (dates.isEmpty()) emptyList() else places(BOOKING).mapNotNull(::bookingCue)

/** "Sie haben am … einen Termin" and "On … you have an appointment": the date first. */
internal fun DateLine.bookingAfterCues(): List<Cue> = dates.mapNotNull(::bookingAfter)

private fun DateLine.bookingCue(booking: IntRange): Cue? =
    dates
        .firstOrNull { it.range.first > booking.last }
        ?.takeIf { it.range.first - booking.last <= LONGEST_MIDDLE && opensPlainly(booking) }
        ?.let { date ->
            val between = text.substring(booking.last + 1, date.range.first)
            Cue(DateKind.Event, booking.first..booking.last + between.trimEnd().length)
                .takeIf { isHarmlessMiddle(between, weekdayNext = date.weekdays.isNotEmpty()) }
        }

private fun DateLine.bookingAfter(date: WrittenDate): Cue? {
    val from = sentence(date.range).first
    val head = plainWords(folded.substring(from, date.range.first)).joinToString(" ")
    val after =
        when (head) {
            in HAVING -> BOOKED_AFTER
            in DATE_FIRST -> HAVE_AFTER
            else -> null
        }?.takeIf { date.range.first - from <= LONGEST_OPENING }
    return after?.matchAt(folded, date.range.last + 1)?.let { Cue(DateKind.Event, it.range) }
}

/** Whether only a greeting and words of confirming or reminding stand before [place] in its sentence. */
internal fun DateLine.opensPlainly(place: IntRange): Boolean {
    val from = sentence(place).first
    return place.first - from <= LONGEST_OPENING &&
        plainWords(folded.substring(from, place.first)).all { it in OPENING_WORDS }
}

/** The words of an opening, without a greeting before its comma. */
private fun plainWords(opening: String): List<String> {
    val words = opening.split(' ').filter { it.any(Char::isLetterOrDigit) }
    val greeted = words.firstOrNull()?.trimMarks() in GREETINGS
    val past = if (greeted) words.indexOfLast { it.endsWith(',') || it.endsWith('!') } + 1 else 0
    return words.drop(past).map { it.trimMarks() }
}

private fun String.trimMarks(): String = trim { it in MARKS }

private const val LONGEST_OPENING = 120
private const val LONGEST_MIDDLE = 90
private const val MARKS = ",:!.-*•|>· "

private val BOOKING = overlappingWords(BOOKING_NOUNS)

/** Heads that say who has the booking, and heads that only lead to the date. */
private val HAVING = setOf("sie haben am", "du hast am", "ihr habt am")
private val DATE_FIRST = setOf("am", "on", "le", "il")

private const val AT = """,?(?: (?:um|at|a|alle) [\d:.h]{1,6}(?: uhr| am| pm)?)?"""
private const val THEN_NOTHING =
    """(?=$|[.!?]| (?:bei|mit|in|im|um|at|with|chez|avec|presso|con)(?![\p{L}]))"""

private val BOOKED_AFTER =
    Regex("""$AT (?:einen|ein) (?:neuen |nachsten )?\p{L}{0,20}termin$THEN_NOTHING""")
private val HAVE_AFTER =
    Regex(
        """$AT (?:haben sie|hast du|you have|vous avez|ha|hai)(?: (?:einen|ein|an|a|un|une))?""" +
            """(?: (?:neuen|new|nachsten))? (?:\p{L}{0,20}termin|appointment|rendez-vous|appuntamento)$THEN_NOTHING""",
    )
