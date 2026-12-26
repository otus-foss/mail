package com.otusfoss.mail.core.dates.domain

import com.otusfoss.mail.core.text.foldedRegex
import kotlinx.datetime.LocalDate

/*
 * "Am 23. November wird der Saal gebraucht. Dieser Kursabend fällt aus." A sentence that points at one
 * session of a series and names no day is about the day of the sentence before, and no other session.
 */

/** These sentences of a mail that [arrived] on that day, each such one with the day it points at. */
internal fun List<Said>.withTheDayPointedAt(arrived: LocalDate): List<Said> =
    mapIndexed { at, said ->
        val day = getOrNull(at - 1)?.dayToPointAt(arrived)
        if (day == null || said.days.isNotEmpty() || !THIS_SESSION.containsMatchIn(said.words)) {
            said
        } else {
            Said(said.words, listOf(day))
        }
    }

/** The one day this sentence names, when it is still to come and not the day somebody wrote or signed up. */
private fun Said.dayToPointAt(arrived: LocalDate): NamedDay? =
    days
        .singleOrNull()
        ?.takeUnless { OF_THE_PAPERWORK.containsMatchIn(words) || AWAY_UNTIL.containsMatchIn(words) }
        ?.takeIf { day -> daysNamed(day.date, arrived)?.all { it >= arrived } == true }

/** One of several meetings: not "dieser Kurs" or "ce cours", which may be all of them. */
private val THIS_SESSION =
    foldedRegex(
        """(?<![\p{L}])(?:diese[rsmn]? (?:kursabend|abend|kurstag|stunde|lektion|training|probe|einheit)|""" +
            """(?:this|that) (?:session|evening(?!')|lesson|rehearsal)|cette (?:séance|soirée|leçon|répétition)|""" +
            """(?:questa|quella) (?:lezione|serata|prova)|quest[oa] incontro)(?![\p{L}])""",
    )

/** "I'm back on 17 May", "bis zum 14. Mai krank", "the next one is on": another day than the session's. */
private val AWAY_UNTIL =
    foldedRegex(
        """(?<![\p{L}])(?:until|till|back|next|bis|wieder|zurück|nächste[rnsm]?|jusqu'(?:au|à)|de retour|""" +
            """prochaine?|fino a(?:l|ll')?|torno|di ritorno|di nuovo|prossim[oa])(?![\p{L}])""",
    )

private val OF_THE_PAPERWORK =
    foldedRegex(
        """(?<![\p{L}])(?:wrote|written|received|sent|e-?mailed|booked on|geschrieben|erhalten|gesendet|""" +
            """geschickt|angemeldet|écrit|reçue?|envoyée?|scritto|ricevut[oa]|inviat[oa])(?![\p{L}])""",
    )
