package com.otusfoss.mail.core.dates.domain

import com.otusfoss.mail.core.text.folded
import com.otusfoss.mail.core.text.foldedRegex

/**
 * Whether nothing in [words], folded, takes back or holds up a visit. What stands under a condition,
 * as "if you can't make it", says nothing about this one.
 */
internal fun nothingIsOff(words: String): Boolean {
    val said =
        FREE_TO_CANCEL.replace(
            CONDITIONAL.replace(STILL_ON.replace(HARMLESS.replace(words, " "), " "), " "),
            " ",
        )
    return !OFF.containsMatchIn(said) && !AWAITS_CONSENT.containsMatchIn(words)
}

/** "12 March 2027 (cancelled)", "Date: tentative 12 March": the line says it of this very day. */
internal fun DateLine.marksTheDayOff(date: WrittenDate): Boolean =
    MARKED_BEFORE.containsMatchIn(folded.substring(0, date.range.first)) ||
        MARKED_AFTER.matchesAt(folded, date.range.last + 1)

private const val MARKED_OFF =
    """(?:$CALLED|called off|entfällt|tentative|provisional(?:ly)?|unconfirmed|(?:not (?:yet )?|to be )confirmed|""" +
        """tbc|vorläufig|provisorisch|unbestätigt|noch offen|zu bestätigen|à confirmer|provisoire|provvisorio|""" +
        """da confermare|non confermat[oa])(?![\p{L}])"""

private val MARKED_BEFORE = foldedRegex("""(?<![\p{L}])$MARKED_OFF ?$""")

/** Past a time and a bracket at most, so a word about something else is out of reach. */
private val MARKED_AFTER = foldedRegex("""[^\p{L}]{0,14}$MARKED_OFF""")

/**
 * Whether the [rest] of a sentence whose verb is still to come is known to be harmless: nothing, a
 * time, a place or a name after a preposition, people, or "is confirmed". Once its first clause has
 * a verb, a further one only has to take nothing back.
 */
internal fun isHarmlessRest(rest: String): Boolean {
    val said = PLACES.replace(IN_BRACKETS.replace(withoutStillOn(rest), " "), " ").trim { it in AROUND }
    if (said.isEmpty()) return nothingIsOff(rest.folded())
    val clauses = said.split(NEXT_CLAUSE).map { it.trim { char -> char in AROUND } }
    val first = clauses.first()
    val others = { clauses.drop(1).all { isHarmlessClause(it) || isAddress(it) } }
    return nothingIsOff(rest.folded()) &&
        isHarmlessClause(first) &&
        (VERB.containsMatchIn(first.lowercase()) || others())
}

/** [words] as written, with what says that nothing changed blanked out. */
private fun withoutStillOn(words: String): String =
    STILL_ON.findAll(words.folded()).fold(words) { kept, found ->
        kept.replaceRange(found.range, " ".repeat(found.value.length))
    }

private fun isHarmlessClause(clause: String): Boolean = isHarmlessMiddle(clause, weekdayNext = false, most = MOST_AFTER)

/** "Bahnhofstrasse 3, Bern" behind a place: names and numbers only. */
private fun isAddress(clause: String): Boolean =
    clause.split(' ').filter { it.isNotEmpty() }.all { it.first().isUpperCase() || it.first().isDigit() }

private const val MOST_AFTER = 16
private const val AROUND = " .!?;:-–|\n"

private val IN_BRACKETS = Regex("""\([^()]{0,60}\)""")

/** Where in a building, and by which clock: "room 3", "2nd floor", "MEZ", "Ortszeit". */
private val PLACES =
    Regex(
        """(?<![\p{L}])(?:(?:[Rr]oom|[Ff]loor|Raum|Zimmer|[Ss]alle|[Ss]ala|[Ss]uite|[Gg]ate|Gleis) [\p{L}\d]{1,6}|""" +
            """\d{1,2}(?:st|nd|rd|th|\.)? (?:[Ff]loor|Stock|OG)|Ortszeit|local time|ET|EST|CET|CEST|MEZ|MESZ|""" +
            """GMT|UTC|BST)(?![\p{L}])""",
    )
private val NEXT_CLAUSE = Regex(""",| [-–|] | (?:and|und|et|ed|e) (?!\d)""")

/** Read in the text as written, where "è" is not "e" and "a été" keeps its accents. */
internal val VERB =
    foldedRegex(
        """(?<![\p{L}])(?:is|are|was|were|has|have|been|will|ist|sind|war|wurde|wird|findet|est|sera|è|sarà|""" +
            """booked|scheduled|confirmed|set|reserved|bestätigt|gebucht|geplant|reserviert|confirmée?|prévue?|""" +
            """fixée?|réservée?|confermat[oa]|fissat[oa]|prenotat[oa]|aura lieu)(?![\p{L}])""",
    )
private val CONDITIONAL =
    Regex(
        """(?<![\p{L}])(?:if|unless|in case|falls|wenn|sollten?|sofern|si|se|s'il|qualora)""" +
            """(?![\p{L}])[^,;:!?]*""",
    )

/** "If you agree, …" is an offer. Read before [CONDITIONAL] blanks every condition. */
private val AWAITS_CONSENT =
    foldedRegex(
        """(?<![\p{L}])(?:(?:if|provided)(?: that)? you|(?:falls|wenn|sofern) (?:sie|du|ihr)|si (?:vous|tu)|se)""" +
            """(?![\p{L}])(?:(?!n't|(?<![\p{L}])(?:not|nicht|pas|non)(?![\p{L}]))[^,.;:!?]){0,40}?""" +
            """(?<![\p{L}])(?:agree|accept|approve|consent|zustimmen|zustimmst|einverstanden|annehmen|acceptez|""" +
            """acceptes|d'accord|accetta|accettate|d'accordo)(?![\p{L}])""",
    )

/** A day until which the reader may cancel for free takes nothing back and is no limit to keep. */
internal val FREE_TO_CANCEL =
    foldedRegex(
        """(?<![\p{L}])(?:(?:free|kostenlose[rn]?|kostenfreie[rn]?|gratis) """ +
            """(?:cancell?ation|storn|abmeld)\p{L}{0,9}|""" +
            """(?:kostenlos|kostenfrei|gratis) (?:storn|annullier)\p{L}{0,9}|stornierbar|annullierbar|""" +
            """cancel (?:for )?(?:free|at no (?:cost|charge))(?: of charge)?|""" +
            """(?:storn|abmeld|cancell?ation|annulation|annuler|cancellazione|annullamento|disdetta)\p{L}{0,9} """ +
            """(?:kostenlos|kostenfrei|gratis|free(?: of charge)?|gratuite?|gratuitement|sans frais|""" +
            """gratuit[ao]|senza (?:costi|spese|penali))(?= :?(?:bis|until|before|jusqu|avant|entro|fino)))""",
    )

/** What a reader is asked not to do, and words of money or size that say nothing of the visit. */
private val HARMLESS =
    foldedRegex(
        """(?<![\p{L}])(?:(?:do not|don't|should not|must not|please not) (?:eat|drink|arrive|come|park|smoke|""" +
            """wear|bring|shave|apply|drive|forget)[^.!?,;]*|""" +
            """(?:kommen|essen|trinken|parken|rauchen|erscheinen|vergessen) sie[^.!?,;]{0,30} nicht[^.!?,;]*|""" +
            """(?:essen|trinken) sie[^.!?,;]{0,30} nichts|bitte nicht (?:früher|essen|trinken|rauchen)[^.!?,;]*|""" +
            """ne (?:venez|mangez|buvez|fumez|vous presentez|vous garez|pas (?:manger|boire|venir))""" +
            """(?: pas)?[^.!?,;]*|non (?:mangiare|bere|mangi|beva|arrivare|arrivate|presentarti|presentarsi)""" +
            """[^.!?,;]*|non[- ](?:refundable|remboursable|rimborsabile)|nicht (?:erstattungsfähig|erstattbar)|""" +
            """full (?:service|check|health|body|day|set|clean)|voll (?:ausgestattet|möblierte?|klimatisiert)|""" +
            """(?:service|tagliando) complet[o]?|""" +
            // "Und kann online verschoben werden" says what the reader may do.
            """$PERMITS(?:(?! nicht(?![\p{L}])| muss)[^.!?,;]){0,60}? (?:storniert|abgesagt|verschoben)""" +
            """(?: (?:oder|und) \p{L}{3,20})? werden)(?![\p{L}])""",
    )

/** "Hasn't been moved" takes nothing back. */
private val STILL_ON =
    Regex(
        """(?<![\p{L}])(?:(?:(?:has|have|is|was)(?: not|n't))(?: been)? (?:moved|cancell?ed|changed|rescheduled|""" +
            """postponed)|(?:ist|wurde) nicht (?:verschoben|verlegt|abgesagt|storniert)|""" +
            """n'a pas ete (?:annulee?|reportee?|deplacee?)|non e stat[oa] (?:annullat|spostat|rinviat)[oa])""" +
            """(?![\p{L}])""",
    )

/** A negation, or a word for cancelled, moved, delayed, not yet certain, full or cheaper. */
private val OFF =
    foldedRegex(
        """n't|(?<![\p{L}])(?:not|no(?![.]| ?\d)|never|nicht|nichts|kein\p{L}{0,2}|pas|aucune?|non|cannot|""" +
            """cancell?ed|cancelling|cancellation|called off|moved|rescheduled|postponed|delayed|delay|pending|""" +
            """waiting ?list|wait ?list(?:ed)?|declined|provisional(?:ly)?|tentative|full|reduced|unavailable|""" +
            """storniert|abgesagt|gestrichen|entfällt|fällt|verschoben|verlegt|verspät\p{L}{0,5}|ausstehend|""" +
            """warteliste|abgelehnt|vorläufig|ausgebucht|voll|ermässigt|reduziert|annulee?s?|supprimee?|""" +
            """reportee?|deplacee?|retard\p{L}{0,2}|en attente|liste d'attente|refusee?|provisoire|complete?t|""" +
            """reduite?|annullat\p{L}|cancellat\p{L}|soppress\p{L}|rinviat\p{L}|spostat\p{L}|ritardo|""" +
            """in attesa|lista d'attesa|rifiutat\p{L}|provvisori\p{L}|al completo|ridott\p{L}|""" +
            """(?:find|arrange|agree) (?:a )?(?:new|another) (?:date|time)|neuen termin (?:finden|vereinbaren)|""" +
            """trouver une (?:nouvelle|autre) date|trovare (?:una nuova|un'altra) data)(?![\p{L}])""",
    )
