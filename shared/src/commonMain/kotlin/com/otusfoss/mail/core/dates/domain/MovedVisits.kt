package com.otusfoss.mail.core.dates.domain

import com.otusfoss.mail.core.text.foldedRegex
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime

/*
 * Whether a mail that takes a visit back moves it or cancels it, in the four languages. A moved visit
 * keeps the date that the mail's own calendar file gives.
 */

/**
 * Whether [said], which calls a visit off, moves it to a time that the mail has. "Moved" says so by
 * itself. "Postponed" leaves the day open unless the mail says where the new one is. A cancellation
 * moves nothing, except where what is attached replaces the booking.
 */
internal fun movesIt(
    said: List<Said>,
    all: List<Said>,
): Boolean {
    val mail = all.map { it.words }
    val calling = said.map { it.words }
    return when {
        mail.any { REPLACED.containsMatchIn(it) && ATTACHED.containsMatchIn(it) } -> true
        calling.any(::cancelsIt) || leavesTheDayOpen(mail) -> false
        mail.any(::asksToArrangeAnotherDay) && !saysWhereTheNewTimeIs(said, mail) -> false
        calling.any(MOVED::containsMatchIn) -> true
        else -> calling.any(POSTPONED::containsMatchIn) && saysWhereTheNewTimeIs(said, mail)
    }
}

/**
 * "Your previous appointment has been cancelled" beside a move is about the old time, and "cancelled and
 * rescheduled" is a move. "Cancelled and will be rescheduled" has no new time yet.
 */
private fun cancelsIt(sentence: String): Boolean =
    CANCELLED.containsMatchIn(sentence) &&
        !THE_OLD_ONE.containsMatchIn(sentence) &&
        !CANCELLED_AND_MOVED.containsMatchIn(sentence)

/**
 * The days that a sentence after the one that gave the [newDays] cancels in their turn: "The
 * appointment on 19 March has since been cancelled", or without a day "The new appointment has been
 * cancelled". One that gives an hour may mean the hour that the visit had before, unless it is one of
 * the [newTimes].
 */
internal fun daysCancelledAgain(
    mail: List<Said>,
    newDays: Set<LocalDate>,
    newTimes: Set<LocalTime>,
    arrived: LocalDate,
): List<LocalDate> =
    mail
        .dropWhile { said -> said.days.none { daysNamed(it.date, arrived).orEmpty().any(newDays::contains) } }
        .drop(1)
        .filter { CANCELLED.containsMatchIn(it.words) }
        .filter { !NAMES_AN_HOUR.containsMatchIn(it.words) || saysOneOf(it.words, newTimes) }
        .filter { saysCalledOff(it.words) }
        .flatMap { said ->
            if (THE_NEW_ONE_IS_OFF.containsMatchIn(said.words)) newDays else Taken.of(listOf(said), arrived).days
        }

/** Whether an hour right after a day of the folded [sentence] is one of [times]. */
private fun saysOneOf(
    sentence: String,
    times: Set<LocalTime>,
): Boolean {
    val line = DateLine(sentence)
    return line.dates.any { line.timeAfter(it.range.last)?.start in times }
}

internal fun leavesTheDayOpen(mail: List<String>): Boolean =
    saysNeedsNewDay(mail) ||
        mail.any { NEW_ONE.containsMatchIn(it) && STILL_TO_COME.containsMatchIn(it) && !it.isSupposed() }

private fun saysWhereTheNewTimeIs(
    said: List<Said>,
    mail: List<String>,
): Boolean =
    mail.any(ATTACHED::containsMatchIn) ||
        said.any { sentence -> sentence.days.any { NEW_DAY.containsMatchIn(it.lead) } }

private const val MOVE_WORDS =
    """(?<![\p{L}])mov(?:ed?|ing)(?![\p{L}])|reschedul|verschieb|verschob|verlegt|deplace|spostat"""
private val MOVED = Regex(MOVE_WORDS)
private val POSTPONED = Regex("""postpon|reporte|rinviat""")
private val CANCELLED = Regex("""$CALLED|called off""")
private val THE_NEW_ONE_IS_OFF =
    Regex(
        """(?<![\p{L}])(?:new|neue[rns]?|nouveau|nouvel(?:le)?|nuov[oa]) (?:appointment|booking|reservation|""" +
            """date|time|slot|termin|buchung|rendez-vous|appuntamento|prenotazione) [^.!?,;]{0,30}?""" +
            """(?:$CALLED|called off)""",
    )
private val CANCELLED_AND_MOVED =
    Regex(
        """(?:$CALLED)[^ ]* (?:and|und|et|e) (?:(?!(?:will|to|not|can|cannot|wird|werden|nicht|sera|ne|n'|sara|""" +
            """non|si) )[^ ]{1,12} ){0,5}(?:$MOVE_WORDS)""",
    )
private val THE_OLD_ONE =
    foldedRegex(
        """(?<![\p{L}])(?:previous|old|original|earlier|bisherige[rnms]?|alte[rnms]?|ursprüngliche[rnms]?|""" +
            """ancien(?:ne)?|precedente?|initiale?|vecchi[oa]|originari[oa])(?![\p{L}])""",
    )
private val REPLACED = Regex("""replaced|ersetzt|remplace|sostituit""")
private val ATTACHED =
    foldedRegex("""attach|enclos|anhang|angehängt|anbei|beigefügt|beiliegend|ci-joint|piece jointe|en annexe|allegat""")
private val NEW_ONE =
    Regex(
        """(?<![\p{L}])(?:new|another|neue[rnms]?|ersatz(?:termin|datum)|nouveau|nouvel(?:le)?|autre|""" +
            """nuov[oa]|un'altra)(?![\p{L}])""",
    )
private val STILL_TO_COME =
    Regex(
        """(?<![\p{L}])(?:will (?:be )?(?:announced?|confirm(?:ed)?|communicated|shared|follow)|""" +
            """to (?:be (?:announced|confirmed)|follow)|tb[acd]|(?:will|'ll) (?:be in touch|contact you|""" +
            """let you know|get back)|melden uns|folgt|(?:wird|werden)(?: \p{L}{1,10}){0,2} """ +
            """(?:bekannt|mitgeteilt)|teilen wir|sera communiquee?|reviendrons vers|recontacterons|""" +
            """comunicheremo|sara comunicat[oa]|faremo sapere|contatteremo|da definire|da destinarsi)""" +
            """(?![\p{L}])""",
    )
