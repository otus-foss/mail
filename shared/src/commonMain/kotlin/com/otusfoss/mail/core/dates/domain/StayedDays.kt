package com.otusfoss.mail.core.dates.domain

import com.otusfoss.mail.core.text.foldedRegex
import kotlinx.datetime.daysUntil

/*
 * A stay written from a day to a day beside a word of booking: "your room from 3 to 10 July", "Ihre
 * Buchung vom 3. bis 10. Juli". It starts on the first. A stay is short, so a period of a policy, an
 * offer, a closure or an absence is none.
 */

/** The first days of the stays [lines] write. */
internal fun writtenStays(
    lines: List<DateLine>,
    context: SourceContext,
): List<Mention> = lines.distinct().flatMap { line -> line.dates.indices.mapNotNull { line.stayTo(it, context) } }

/** The start of the stay whose last day is the date at [index]. */
private fun DateLine.stayTo(
    index: Int,
    context: SourceContext,
): Mention? {
    val last = dates[index]
    val first = joinedBefore(index) ?: dayNumberBefore(last) ?: return null
    val head = folded.substring(maxOf(0, first.range.first - LONGEST_LEAD), first.range.first)
    val terms = folded.substring(sentence(first.range.first..last.range.last))
    // Words between the two may tell of anything, so then the sentence has to say the stay is held.
    val beside = BOOKED_THING.containsMatchIn(head) || (STAY_LEAD.containsMatchIn(head) && HELD.containsMatchIn(terms))
    val booked = beside && statesAStay(terms)
    val cue = Cue(DateKind.Event, first.range)
    return mention(first, cue, follows = false, context)?.takeIf { booked && it.lastsUntil(last, context) }
}

/** The date before [index], when "to" or a dash joins the two. */
private fun DateLine.joinedBefore(index: Int): WrittenDate? =
    dates.getOrNull(index - 1)?.takeIf {
        TO_A_DAY.matches(folded.substring(it.range.last + 1, dates[index].range.first))
    }

/** "vom 3. bis 10. Juli": the first day borrows the month and the year of the second. */
private fun DateLine.dayNumberBefore(last: WrittenDate): WrittenDate? {
    val from = maxOf(0, last.range.first - LONGEST_JOIN)
    val number = DAY_NUMBER.find(folded.substring(from, last.range.first))?.groups?.get(1) ?: return null
    val day = number.value.toInt()
    val readings = last.readings.filter { day < it.day }.map { it.copy(day = day) }
    return writtenDate(from + number.range.first..from + number.range.last, readings)
}

/** Whether the sentence tells of a stay, and not of what may be done or had between two days. */
private fun statesAStay(sentence: String): Boolean =
    nothingIsOff(sentence) && !sentence.trimEnd().endsWith('?') && !TERMS.containsMatchIn(sentence)

private fun Mention.lastsUntil(
    last: WrittenDate,
    context: SourceContext,
): Boolean {
    val ends = possibleDays(last, context.arrived, DateKind.Event).orEmpty()
    return days.any { start -> ends.any { start.daysUntil(it) in 1..LONGEST_STAY } }
}

private const val LONGEST_LEAD = 80
private const val LONGEST_JOIN = 24
private const val LONGEST_STAY = 31

/** "3 July to", "3 July - ", "3 juillet au". */
private val TO_A_DAY = Regex(""" ?(?:-|bis|to|au|al|a|until) (?:\p{L}{2,10}\.?,? )?""")
private val DAY_NUMBER =
    Regex("""(?<![\p{L}\d.:])(\d{1,2})(?:\.|er|st|nd|rd|th|°|º)? ?(?:-|bis|to|au|al|a|until) (?:\p{L}{2,10}\.?,? )?$""")

private const val THINGS =
    """booking|reservation|stay|room|booked|reserved|buchung|reservierung|aufenthalt|zimmer|ferienwohnung|""" +
        """gebucht|reserviert|séjour|réservation|chambre|appartement|réservée?|la vôtre|prenotazione|""" +
        """soggiorno|camera|appartamento|prenotat[oa]|la vostra|dates|daten"""

/** "From" and a weekday before the first day. */
private const val INTO_A_DAY = """[ ,:|-]{1,3}(?:(?:from|vom|von|du|dal|da) )?(?:\p{L}{2,10}\.?,? )?$"""

/** "Your stay: 3 July", "La prenotazione è da venerdì": the thing and then its days. */
private val BOOKED_THING = foldedRegex("""(?<![\p{L}])(?:$THINGS)(?: (?:is|ist|est|è))?$INTO_A_DAY""")

/** As [BOOKED_THING], with at most three words that tell which one. */
private val STAY_LEAD = foldedRegex("""(?<![\p{L}])(?:$THINGS)(?![\p{L}])(?: [\p{L}'-]{1,16}){0,3}?$INTO_A_DAY""")

private val HELD =
    foldedRegex(
        """(?<![\p{L}])(?:confirm\p{L}{0,4}|bestätig\p{L}{0,4}|conferm\p{L}{0,6}|booked|reserved|gebucht|""" +
            """reserviert|réservée?|prenotat[oa]|vous attend|wartet auf|awaits|ti aspetta|vi aspetta)(?![\p{L}])""",
    )

/** What may be done, had or paid between two days is a term, not a stay. */
private val TERMS =
    foldedRegex(
        """%|(?<![\p{L}])(?:can|may|kann|können|peut|pouvez|può|potete|free|gratis|gratuite?|kostenlos|""" +
            """möglich|possible|possibile|available|verfügbar|disponibles?|indisponibles?|disponibil[ei]|open|""" +
            """offen|geöffnet|ouverte?s?|apert[oaie]|closed|geschlossen|fermée?s?|chius[oaie]|valid|gültig|""" +
            """valables?|valid[oae]|sale|offer|offre|offerta|aktion|rabatt|remise|sconto)(?![\p{L}])""",
    )
