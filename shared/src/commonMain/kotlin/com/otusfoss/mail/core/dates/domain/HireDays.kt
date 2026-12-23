package com.otusfoss.mail.core.dates.domain

import com.otusfoss.mail.core.text.foldedRegex
import com.otusfoss.mail.core.text.wholeWords
import kotlinx.datetime.LocalDate

/*
 * A hire with both its ends timed: "Abholung | 30. April, 8:00" over "Rückgabe | 1. Mai, 18:00".
 * The pick-up is when to be there, and the day to bring the thing back is no second date.
 */

/** The [mentions] of a mail, where a hire it sets out speaks by its pick-up alone. */
internal fun List<DateLine>.startingAHire(
    mentions: List<Mention>,
    context: SourceContext,
): List<Mention> {
    val (pickUp, back) = hire(context) ?: return mentions
    return mentions.filterNot { it.days == back } + pickUp
}

/** The visit at the first timed pick-up, and the days of the timed return below it. */
private fun List<DateLine>.hire(context: SourceContext): Pair<Mention, Set<LocalDate>>? {
    val pickUp = indices.firstNotNullOfOrNull { timedDay(it, PICK_UP) } ?: return null
    val back = (pickUp.at + 1..lastIndex).firstNotNullOfOrNull { timedDay(it, RETURN) } ?: return null
    val days = possibleDays(back.date, context.arrived, DateKind.Event) ?: return null
    val time = checkNotNull(pickUp.beside)
    return outing(pickUp, time, context)
        ?.takeIf { context.speaksOfAHire(subList(maxOf(0, pickUp.at - ROWS_ABOVE), back.at + 1)) }
        ?.let { it.asDeparture() to days }
}

/**
 * The subject, the first lines or the rows speak of a booking or a hire, which is paid for too. A
 * quote and an offer book nothing, a parcel is no hire, and a library's loan is due back on its day.
 */
private fun SourceContext.speaksOfAHire(rows: List<DateLine>): Boolean {
    val said = "$subject ${words.opening} ${rows.joinToString(" ") { it.folded }}"
    val booked = BlockWords.visit.containsMatchIn(said) || HIRE.containsMatchIn(said)
    return booked && !words.advert && !NO_HIRE.containsMatchIn(said)
}

private fun List<DateLine>.timedDay(
    at: Int,
    label: Regex,
): Day? = daysAt(at, label).firstOrNull { it.beside != null }

private const val ROWS_ABOVE = 2

private val HIRE =
    wholeWords(
        listOf("rental", "hire", "location", "noleggio", "miet\\p{L}{0,14}", "reserviert", "gebucht") +
            listOf("réservée?", "prenotat[oa]"),
    )
private val NO_HIRE =
    wholeWords(
        listOf("devis", "preventivo", "kostenvoranschlag", "quotation", "quote", "angebot", "offer", "offre") +
            listOf("offerta", "parcel", "paket", "colis", "pacco", "library", "bibliothek", "bibliothèque") +
            listOf("biblioteca"),
    )

private const val OPENS = """^[ *•-]{0,3}"""

private val PICK_UP =
    foldedRegex(
        OPENS +
            """(pick-?up(?: date| time)?|collect(?:ion)?(?: from| date)?|abholung|anmietung|übernahme|""" +
            """mietbeginn|retrait|prise en charge|depart|ritiro|data di ritiro|presa in consegna)(?![\p{L}])""",
    )
private val RETURN =
    foldedRegex(
        OPENS +
            """(return(?: by| date| time)?|drop-?off|rückgabe(?: bis)?|abgabe|mietende|retour|restitution|""" +
            """riconsegna|restituzione|ritorno|consegna del veicolo)(?![\p{L}])""",
    )
