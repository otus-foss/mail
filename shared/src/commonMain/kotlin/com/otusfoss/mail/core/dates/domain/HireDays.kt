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
    val hire = hire(context) ?: return mentions
    return mentions.filterNot(hire::isItsReturn) + hire.pickUp
}

private class Hire(
    val pickUp: Mention,
    private val returnDays: Set<LocalDate>,
    private val returnRow: String,
) {
    /** A visit on the return day, or what the return's own row says. A payment due that day stays. */
    fun isItsReturn(mention: Mention): Boolean =
        mention.days == returnDays && (mention.kind == DateKind.Event || mention.words.text in returnRow)
}

/** The visit at the first timed pick-up, and the timed return below it. */
private fun List<DateLine>.hire(context: SourceContext): Hire? {
    val pickUp = indices.firstNotNullOfOrNull { timedDay(it, PICK_UP) } ?: return null
    val back =
        (pickUp.at + 1..lastIndex)
            .firstNotNullOfOrNull { timedDay(it, RETURN) }
            ?.takeIf { context.speaksOfAHire(subList(maxOf(0, pickUp.at - ROWS_ABOVE), it.at + 1)) }
    val days = back?.let { possibleDays(it.date, context.arrived, DateKind.Event) }
    val start = outing(pickUp, checkNotNull(pickUp.beside), context)?.asDeparture()
    return if (days == null || start == null) null else Hire(start, days, this[back.at].text)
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
