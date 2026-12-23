package com.otusfoss.mail.core.dates.domain

import com.otusfoss.mail.core.text.folded
import com.otusfoss.mail.core.text.foldedRegex
import com.otusfoss.mail.core.text.overlappingWords

/**
 * The bookings on this line whose sentence holds no surprise: an opening of confirming or reminding,
 * the booking, small words and names, the date. The visit has to be the reader's, and the sentence
 * is read to its end, as [BookingLead.isStated] says. An unknown word gives nothing.
 */
internal fun DateLine.bookingCues(): List<Cue> =
    if (dates.isEmpty()) emptyList() else places(BOOKING).mapNotNull(::bookingCue)

/** "Sie haben am … einen Termin" and "On … you have an appointment": the date first. */
internal fun DateLine.bookingAfterCues(): List<Cue> = dates.mapNotNull(::bookingAfter)

private fun DateLine.bookingAfter(date: WrittenDate): Cue? {
    val from = sentence(date.range).first
    val head = plainWords(folded.substring(from, date.range.first)).joinToString(" ")
    val after =
        when (head) {
            in HAVING -> BOOKED_AFTER
            in DATE_FIRST -> HAVE_AFTER
            in BEING -> DOWN_AFTER
            else -> null
        }?.takeIf { date.range.first - from <= LONGEST_OPENING }
    return after
        ?.matchAt(folded, date.range.last + 1)
        ?.takeIf { nothingIsOff(folded.substring(it.range.last + 1, sentence(date.range).last + 1)) }
        ?.let { Cue(DateKind.Event, it.range) }
}

private fun DateLine.bookingCue(booking: IntRange): Cue? =
    dates
        .firstOrNull { it.range.first > booking.last }
        ?.takeIf { it.range.first - booking.last <= LONGEST_MIDDLE && mayOpen(booking) }
        ?.let { cueUpTo(booking, it) }

/** "Your vehicle AB12 CDE is booked in for" names a number plate, which no list of words holds. */
private fun DateLine.mayOpen(booking: IntRange): Boolean =
    opensPlainly(booking) ||
        (folded.substring(booking).startsWith("booked in") && YOUR_THING.containsMatchIn(sentenceText(booking)))

/** The cue from [booking] to [date] when the words between, the reader and the rest all hold. */
private fun DateLine.cueUpTo(
    booking: IntRange,
    date: WrittenDate,
): Cue? {
    val between = text.substring(booking.last + 1, date.range.first)
    val opening = plainWords(folded.substring(sentence(booking).first, booking.first)).joinToString(" ")
    val after = folded.substring(date.range.last + 1, sentence(date.range).last + 1)
    val lead = BookingLead(opening, folded.substring(booking), between.lowercase(), after)
    val holds =
        isHarmlessMiddle(between, weekdayNext = date.weekdays.isNotEmpty()) &&
            lead.isTheReaders &&
            readsToItsEnd(date, lead.isStated)
    val range = booking.first..booking.last + between.trimEnd().length
    return Cue(DateKind.Event, range, anew = lead.saysNew).takeIf { holds }
}

/** Whether what follows [date] in its sentence leaves the visit standing on that day. */
private fun DateLine.readsToItsEnd(
    date: WrittenDate,
    stated: Boolean,
): Boolean {
    val after = timeAfter(date.range.last)?.end ?: (date.range.last + 1)
    val end = sentence(date.range).last + 1
    val rest = if (after < end) text.substring(after, end) else ""
    return if (stated) nothingIsOff(rest.folded()) else isHarmlessRest(rest)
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
private val YOUR_THING = Regex("""^your (?:vehicle|car|van|bike)(?![\p{L}])[^,;:?]{0,30} booked in """)

/** Heads that say who has the booking, and heads that only lead to the date. */
private val HAVING = setOf("sie haben am", "du hast am", "ihr habt am")
private val DATE_FIRST = setOf("am", "on", "le", "il")
private val BEING = setOf("du bist am", "sie sind am", "ihr seid am")

private const val AT = """,?(?: (?:um|at|a|alle) [\d:.h]{1,6}(?: uhr| am| pm)?)?"""
private const val THEN_NOTHING =
    """(?=$|[.!?]| (?:bei|mit|in|im|um|at|with|chez|avec|presso|con)(?![\p{L}]))"""

private const val DATED_TERMIN = "(?:$TERMIN|$PICK_UP_TERMIN)"

private val BOOKED_AFTER =
    foldedRegex("""$AT (?:einen|ein) (?:neuen |nächsten )?$DATED_TERMIN$THEN_NOTHING""")

/** "Du bist am … eingetragen": German puts the word for being booked last. */
private val DOWN_AFTER = Regex("""$AT (?:eingetragen|angemeldet|vorgemerkt|eingeplant|gebucht)$THEN_NOTHING""")

private val HAVE_AFTER =
    foldedRegex(
        """$AT (?:haben sie|hast du|you have|vous avez|ha|hai)(?: (?:einen|ein|an|a|un|une))?""" +
            """(?: (?:neuen|new|nächsten))? (?:$DATED_TERMIN|appointment|rendez-vous|appuntamento)$THEN_NOTHING""",
    )
