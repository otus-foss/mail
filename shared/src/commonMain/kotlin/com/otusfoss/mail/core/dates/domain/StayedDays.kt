package com.otusfoss.mail.core.dates.domain

import com.otusfoss.mail.core.text.foldedRegex
import com.otusfoss.mail.core.text.openingGroup
import com.otusfoss.mail.core.text.wordsBefore
import kotlinx.datetime.LocalDate
import kotlinx.datetime.daysUntil

/*
 * A stay written from a day to a day beside a word of booking, or said by the host who expects the
 * reader: "your room from 3 to 10 July", "Ihre Buchung vom 3. bis 10. Juli", "nous vous attendons du
 * 3 au 10". It starts on the first. A stay is short, so a period of a policy, an offer, a closure or
 * an absence is none.
 */

/** The first days of the stays [lines] write; with [endingOn], only of those that end on such a day. */
internal fun writtenStays(
    lines: List<DateLine>,
    context: SourceContext,
    endingOn: Set<LocalDate>? = null,
): List<Mention> =
    lines.distinct().flatMap { line ->
        line.dates.indices
            .filter { endingOn == null || line.dates[it].isOneOf(endingOn) }
            .mapNotNull { line.stayTo(it, context) }
    }

private fun WrittenDate.isOneOf(days: Set<LocalDate>): Boolean =
    readings.any { reading -> days.any { reading.near(it) == it } }

/** The start of the stay whose last day is the date at [index]. */
private fun DateLine.stayTo(
    index: Int,
    context: SourceContext,
): Mention? {
    val last = dates[index]
    val first = joinedBefore(index) ?: dayNumberBefore(last) ?: return null
    val head = folded.wordsBefore(first.range.first, LONGEST_LEAD)
    val terms = folded.substring(sentence(first.range.first..last.range.last))
    // Words between the two may tell of anything, so then the sentence has to say the stay is held.
    val beside =
        BOOKED_THING.containsMatchIn(head) || HOST_LEAD.containsMatchIn(head) ||
            (STAY_LEAD.containsMatchIn(head) && HELD.containsMatchIn(terms))
    val booked = beside && statesAStay(terms)
    val cue = Cue(DateKind.Event, first.range)
    return mention(first, cue, follows = false, context)?.takeIf { booked && it.lastsUntil(last, context) }
}

/**
 * Whether a sentence of [line] confirms the reader's own stay or the days of one, or a host says from
 * which day they have the reader, which settles it with no other word.
 */
internal fun confirmsAStay(line: DateLine): Boolean =
    line.sentences().any {
        val theirs = STAY_OF_THEIRS.containsMatchIn(it) || DAYS_OF_A_STAY.containsMatchIn(it)
        val told = HOSTS_FROM.containsMatchIn(it) || COMES_AND_STAYS.containsMatchIn(it)
        ((theirs && it.statesAny(CONFIRMED)) || told || BOOKING_CONFIRMED.matches(it)) && statesAStay(it)
    }

/** The date before [index], when "to" or a dash joins the two. */
private fun DateLine.joinedBefore(index: Int): WrittenDate? =
    dates.getOrNull(index - 1)?.takeIf {
        TO_A_DAY.matches(folded.substring(it.range.last + 1, dates[index].range.first))
    }

/** Whether [date] closes "vom 3. bis 10. Juli", so nothing starts on it. */
internal fun DateLine.endsAStay(date: WrittenDate): Boolean = dayNumberBefore(date) != null

/** As [endsAStay] with the word that opens it, since "Rechnung 12 bis 17. Januar" is no stretch of days. */
internal fun DateLine.endsAStretch(date: WrittenDate): Boolean =
    dayNumberBefore(date)?.let { FROM.containsMatchIn(folded.substring(0, it.range.first)) } == true

/** "vom 3. bis 10. Juli": the first day borrows the month and the year of the second. */
internal fun DateLine.dayNumberBefore(last: WrittenDate): WrittenDate? {
    val from = maxOf(0, last.range.first - LONGEST_JOIN)
    val number = DAY_NUMBER.find(folded.substring(from, last.range.first)) ?: return null
    val day = number.groupValues[1].toInt()
    val readings = last.readings.filter { day < it.day }.map { it.copy(day = day) }
    return writtenDate(from + number.openingGroup.first..from + number.openingGroup.last, readings)
}

/** Whether the sentence tells of a stay, and not of what may be done or had between two days. */
private fun statesAStay(sentence: String): Boolean =
    nothingIsOff(sentence) && !sentence.trimEnd().endsWith('?') && !ASKS_TO_CONFIRM.containsMatchIn(sentence) &&
        !TERMS.containsMatchIn(STILL_HELD.replace(sentence, " "))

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

private val FROM =
    Regex("""(?<![\p{L}])(?:from|vom|von|du|dal|between|zwischen) (?:(?:dem|the) )?(?:\p{L}{2,10}\.?,? )?$""")

/** "Sie kommen am 8. und bleiben bis 11.": the day the reader leaves, said as how long they stay. */
private const val AND_STAY =
    """ (?:und (?:bleiben|bleibst) bis|and (?:stay|you stay)(?:ing)? (?:until|till)|et (?:vous )?restez """ +
        """jusqu'au|e (?:vi )?(?:fermate|restate|rimanete) fino a(?:l)?) """

/** "3 July to", "3 July - ", "3 juillet au", "14.–17. Januar", "dal 4 all'11". */
private const val TO =
    """(?: ?- ?| ?(?:bis(?: zum)?|to|through|thru|au|al|a|until) | ?all'|,?$AND_STAY)(?:\p{L}{2,10}\.?,? )?"""
private val TO_A_DAY = Regex(TO)
private val DAY_NUMBER =
    Regex("""(?<![\p{L}\d.:])(\d{1,2})(?:\.|er|st|nd|rd|th|°|º)?$TO$""")

private const val THINGS =
    """booking|reservation|stay|room|booked|reserved|buchung|reservierung|aufenthalt|zimmer|ferienwohnung|""" +
        """gebucht|reserviert|séjour|réservation|chambre|appartement|réservée?|la vôtre|prenotazione|""" +
        """soggiorno|camera|appartamento|prenotat[oa]|la vostra|dates|daten|cabin|cottage|chalet|bungalow|""" +
        """ferienhaus|stellplatz|gîte|emplacement|piazzola"""

/** What is rented for other ends too, so the sentence has to say it is held. */
private const val HELD_THINGS =
    """$THINGS|car|vehicle|boat|pitch|house|apartment|flat|studio|villa|campsite|hütte|wohnwagen|""" +
        """mietwagen|fahrzeug|voiture|maison|casa|auto|baita|alloggio"""

/** A host says they expect the reader or have them. */
private const val HOSTS =
    """we(?:'re| are)? expecting you|we expect you|we(?:'ve| have)(?: got)? you(?: down| booked| staying)?""" +
        """(?: with us)?|we(?:'ll| will) have you(?: with us)?|wir erwarten (?:sie|euch|dich)|""" +
        """sie kommen|du kommst|ihr kommt|you(?: will|'ll)? arrive|vous arrivez|arrivate|""" +
        """you(?:'ve| have) got the (?:cabin|cottage|chalet|room|house|flat|apartment)|""" +
        """nous (?:vous attendons|t'attendons)|je vous attends|(?:vi|ti|la) aspettiamo"""

/** "From" and a weekday before the first day. */
private const val INTO_A_DAY =
    """[ ,:|-]{1,3}(?:(?:from|for|vom|von|für|du|pour|dal|da|per|am|on|le|il) )?(?:\p{L}{2,10}\.?,? )?$"""

/** "Your stay: 3 July", "La prenotazione è da venerdì": the thing and then its days. */
private val BOOKED_THING = foldedRegex("""(?<![\p{L}])(?:$THINGS)(?: (?:is|ist|est|è))?$INTO_A_DAY""")

/** As [BOOKED_THING], with at most three words that tell which one. */
private val STAY_LEAD =
    foldedRegex("""(?<![\p{L}])(?:$HELD_THINGS)(?![\p{L}])(?: [\p{L}'-]{1,16},?){0,5}?$INTO_A_DAY""")

private val HOST_LEAD = foldedRegex("""(?<![\p{L}])(?:$HOSTS)$INTO_A_DAY""")

private val HOSTS_FROM =
    foldedRegex("""(?<![\p{L}])(?:$HOSTS) (?:from|vom|du|dal|da) (?:\p{L}{2,10}\.?,? )?\p{L}{0,10} ?\d""")

private val STAY_OF_THEIRS =
    foldedRegex(
        """(?<![\p{L}])(?:your|ihr|ihren|dein|deinen|euer|euren|votre|ton|ta|(?:il|la) (?:suo|sua|tuo|tua|vostro|""" +
            """vostra)) (?:\p{L}{1,14} )?(?:stay|room|aufenthalt|zimmer|ferienwohnung|séjour|chambre|appartement|""" +
            """soggiorno|camera|appartamento|cabin|cottage|chalet|pitch|ferienhaus|stellplatz|emplacement|""" +
            """piazzola)(?![\p{L}])""",
    )

private val COMES_AND_STAYS =
    foldedRegex(
        """(?<![\p{L}])(?:sie kommen|du kommst|you(?: will|'ll)? arrive|vous arrivez|arrivate)""" +
            """(?![\p{L}]).{0,60}$AND_STAY""",
    )

/** "The chalet from 27 December", "la casa è vostra dal 4", and not "Paul's stay from". */
private val DAYS_OF_A_STAY =
    foldedRegex(
        """(?<![\p{L}]|'s )(?:$HELD_THINGS)(?![\p{L}])(?: [\p{L}'-]{1,16},?){0,5} (?:from|vom|du|dal|da) """ +
            """(?:\p{L}{2,10}\.?,? )?\d""",
    )

/** A line that only says so, over a table of the days. */
private val BOOKING_CONFIRMED =
    foldedRegex(
        """(?:(?:your )?(?:booking|reservation) (?:is )?confirmed|(?:buchung|reservierung) bestätigt|""" +
            """(?:votre )?réservation (?:est )?confirmée|prenotazione confermata)[.!]?""",
    )

private val STILL_HELD =
    foldedRegex(
        """(?<![\p{L}])(?:booking|reservation|buchung|reservierung|réservation|prenotazione) """ +
            """(?:remains|stays|bleibt|reste|resta|rimane) (?:valid[ao]?|gültig|valable)""",
    )

/** Said as done, and not as "to confirm your stay" or "if you confirm". */
private val CONFIRMED =
    foldedRegex(
        """(?<![\p{L}])(?:confirmed|(?:we|i) confirm|bestätigt|(?:wir|ich) bestätigen?|bestätigen wir|""" +
            """bestätige ich|""" +
            """confirmée?|(?:nous|je) (?:vous )?confirm(?:ons|e)|confermat[oa]|(?:le |vi |ti )?conferm(?:iamo|o)|""" +
            """booked|reserved|gebucht|reserviert|réservée?|prenotat[oa])(?![\p{L}])""",
    )

private val HELD =
    foldedRegex(
        """(?<![\p{L}])(?:confirm\p{L}{0,4}|bestätig\p{L}{0,4}|conferm\p{L}{0,6}|booked|reserved|gebucht|""" +
            """reserviert|réservée?|prenotat[oa]|vous attend|wartet auf|awaits|ti aspetta|vi aspetta)(?![\p{L}])""",
    )

/** "Please confirm your stay" and "if you confirm your booking": the stay is not held yet. */
private val ASKS_TO_CONFIRM =
    foldedRegex(
        """(?:^(?:to )?|(?<![\p{L}])(?:please|kindly|if you|once you|until you|need to|must|remember to|""" +
            """veuillez|merci de|prière de|si vous|pour|si prega di|preghiamo di|se|per|bitte) )""" +
            """(?:confirm|confirmer|confirmez|confermare|conferma|confermi|bestätigen sie|bestätige) """ +
            """(?:your|the|this|ihren?|ihre|deinen?|deine|votre|ta|ton|il (?:suo|tuo)|la (?:sua|tua)) """ +
            """(?:\p{L}{1,14} )?(?:stay|booking|reservation|dates|room|aufenthalt|buchung|reservierung|zimmer|""" +
            """séjour|réservation|chambre|soggiorno|prenotazione|camera)(?![\p{L}])""",
    )

/** What may be done, had or paid between two days is a term, not a stay. */
private val TERMS =
    foldedRegex(
        """%|(?<![\p{L}])(?:$MAY_VERB|""" +
            """can|kann|können|peut|pouvez|può|potete|free|gratis|gratuite?|kostenlos|""" +
            """möglich|possible|possibile|available|verfügbar|disponibles?|indisponibles?|disponibil[ei]|open|""" +
            """offen|geöffnet|ouverte?s?|apert[oaie]|closed|geschlossen|fermée?s?|chius[oaie]|valid|gültig|""" +
            """valables?|valid[oae]|sale|offer|offre|offerta|aktion|rabatt|remise|sconto|stand|booth|fair|""" +
            """salon|foire|messe|fiera|exhibition|exposition|ausstellung|mostra)(?![\p{L}])""",
    )
