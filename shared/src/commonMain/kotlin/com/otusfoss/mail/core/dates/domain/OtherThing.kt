package com.otusfoss.mail.core.dates.domain

import com.otusfoss.mail.core.text.foldedRegex
import com.otusfoss.mail.core.text.wordsAfter
import com.otusfoss.mail.core.text.wordsBefore

/*
 * "I moved the sofa", "we are postponing the fence": what is called off or moved is another thing
 * than the visit. A thing is a word after an article or "my", "our" and the like, so the reader's
 * own ("your appointment", "you") is none.
 */

/** Whether the clause with the calling word speaks of things, none of which is a visit. */
internal fun namesAnotherThing(sentence: String): Boolean =
    !EVERYTHING.containsMatchIn(sentence) &&
        (ANOTHER_OF_THEIRS.containsMatchIn(sentence) || callsOffAThing(sentence))

private fun callsOffAThing(sentence: String): Boolean {
    val clauses =
        DATE_COMMA
            .replace(sentence, "$1")
            .split(CLAUSE_END)
            .filter { CALLING.containsMatchIn(it) }
    // What follows the calling word is what it is done to: "we cancelled the raffle at the concert".
    val named =
        clauses.firstNotNullOfOrNull { clause ->
            val calling = CALLING.find(clause) ?: return@firstNotNullOfOrNull null
            thingsIn(clause.substring(calling.range.first)).firstOrNull()
        }
    val things = named?.let(::listOf) ?: clauses.flatMap(::thingsIn)
    return things.isNotEmpty() && things.none { A_THING_OFF.containsMatchIn(it) && !AN_EXTRA.containsMatchIn(it) }
}

/** "Your prescription has been cancelled": the reader's, and no visit. */
private val ANOTHER_OF_THEIRS =
    foldedRegex(
        """(?<![\p{L}])(?:your|ihre?[nmrs]?|deine?[nmrs]?|votre|ton|ta|(?:il|la) (?:suo|sua|tuo|tua)) """ +
            """(?:prescription|order|card|membership|subscription|request|referral|rezept|bestellung|karte|""" +
            """abo|abonnement|mitgliedschaft|anfrage|überweisung|ordonnance|commande|carte|demande|""" +
            """ricetta|ordine|tessera|iscrizione|richiesta)(?![\p{L}])(?! (?:to cancel|for|on|um|zur?|de|di|pour|""" +
            """per))""",
    )

/** "The clinic has flooded and everything on Thursday is off". */
private val EVERYTHING =
    foldedRegex(
        """(?<![\p{L}])(?:(?:everything|alles|tout|tutto) (?:[^ .!?,]{1,14} ){0,5}?(?:is|are|ist|est|è)|""" +
            """(?:the whole|the entire|den ganzen|toute la|tutta la) (?:evening|night|day|abend|tag|soirée|serata))""" +
            """(?![\p{L}])""",
    )

/** A booking fee is a fee, and a lunch break is no lunch. */
private val AN_EXTRA =
    foldedRegex(
        """(?<![\p{L}])(?:fee|charge|\p{L}{0,12}gebühr|frais|supplément|supplemento|spese|penale|pausa|pause|""" +
            """break)(?![\p{L}])""",
    )

/** The commas of "on Thursday, 8 April," part no clauses. */
private val DATE_COMMA =
    foldedRegex(
        """(mon|tue|wed|thu|fri|sat|sun|\p{L}{0,8}day|\p{L}{3,9}tag|januar|februar|märz|april|mai|juni|juli|""" +
            """august|september|oktober|november|dezember|january|february|march|may|june|july|october|december|""" +
            """\d{1,4}),(?= )""",
    )

/**
 * The words that follow each article, up to the first that is no part of a name for a thing. "At our
 * end" and "wegen der Grippe" tell where or why, so an article after such a word names none.
 */
private fun thingsIn(clause: String): List<String> =
    ARTICLE
        .findAll(clause)
        .filterNot { isPlaced(clause, it.range.first) }
        .mapNotNull { nameAfter(clause, it.range.last + 1) }
        .toList()

/** Whether a word for where or why leads to the article at [start]. Only the words right before it count. */
private fun isPlaced(
    clause: String,
    start: Int,
): Boolean = PLACED.containsMatchIn(clause.wordsBefore(start, PLACED_REACH))

private fun nameAfter(
    clause: String,
    start: Int,
): String? =
    WORD
        .findAll(clause.wordsAfter(start, MAX_NAME))
        .map { it.value }
        .takeWhile { !NO_NAME.matches(it) }
        .take(NAME_WORDS)
        .filterNot { A_TIME.matches(it) || isMonth(it) }
        .joinToString(" ")
        .ifEmpty { null }

private const val PLACED_REACH = 8
private const val MAX_NAME = 60
private const val NAME_WORDS = 3

private val CLAUSE_END = Regex("""[,;:()]| (?:but|aber|mais|ma) """)
private val WORD = Regex("""[\p{L}\d'-]+""")

/** French "a été" and "il a" hold no article. */
private val ARTICLE =
    foldedRegex(
        """(?<![\p{L}])(?:the|a(?! (?:été|du|bien|cause|partir|la|le)(?![\p{L}]))|an|this|that|these|those|""" +
            """my|our|his|her|their|""" +
            """der|die|das|den|dem|ein|eine[mnrs]?|mein(?:e[mnrs]?)?|unser(?:e[mnrs]?)?|sein(?:e[mnrs]?)?|""" +
            """le|la|les|un|une|ce|cet|cette|mon|ma|mes|notre|nos|son|sa|ses|leur|""" +
            """il(?! (?:a|est|sera|y|se|me|vous|nous|faut)(?![\p{L}]))|lo|""" +
            """i(?= \p{L}{2,}i(?![\p{L}]))|gli|uno|una|mi[oa]|nostr[oaie]|miei)""" +
            """(?![\p{L}])|(?<![\p{L}])l'(?!(?:ho|ha|hai|abbiamo|ai|avons|avez)(?![\p{L}]))""",
    )

private val PLACED =
    foldedRegex(
        """(?<![\p{L}])(?:at|on|in|to|for|from|with|of|by|bei|am|an|auf|aus|um|wegen|mit|zu|à|de|pour|chez|avec|""" +
            """sur|""" +
            """per|con|di|da) $""",
    )

private val NO_NAME =
    foldedRegex(
        """(?:to|on|at|in|of|for|from|with|until|till|by|back|forward|nach|hinten|vorne|and|so|as|is|are|was|were|""" +
            """has|have|had|been|will|""" +
            """fällt|findet|geht|klappt|ab|an|am|im|auf|aus|bis|von|vom|zu|zum|zur|mit|für|nicht|leider|wegen|ist|""" +
            """sind|wird|wurde|""" +
            """habe|haben|hat|à|au|aux|de|du|des|en|dans|pour|jusqu|est|sont|été|été|a|al|alle|all|di|del|""" +
            """della|da|per|con|è|e|stat[oa]|che|che|su)|""" +
            """(?:cancel|postpon|reschedul|abge|absag|storn|annul|verschie|verscho|verleg|gestrich|rimand|""" +
            """rinvi|spost|mov|moving)\p{L}*""",
    )

private val A_TIME =
    foldedRegex(
        """\d.*|(?:mon|tues|wednes|thurs|fri|satur|sun)day(?:'s)?|week\p{L}*|month|morning|afternoon|evening|""" +
            """night|time|date|day|following|same|next|whole|""" +
            """(?:mon|diens|donners|frei|sams|sonn)tag|mittwoch|\p{L}{0,10}woche\p{L}*|vormittag|nachmittag|""" +
            """abend|uhr|uhrzeit|zeit|h|pm|tag|monat|gleiche[nr]?|nächste[nr]?|folgende[nr]?|""" +
            """lundi|mardi|mercredi|jeudi|vendredi|samedi|dimanche|semaine|matin|après-midi|soir|jour|heure|""" +
            """mois|même|suivante?|prochaine?|""" +
            """lunedì|martedì|mercoledì|giovedì|venerdì|sabato|domenica|settimana|mattina|pomeriggio|sera|""" +
            """giorno|ora|mese|stessa?|prossim[oa]|seguente""",
    )

/** A word for a visit, a booking or a trip, as far as naming the thing that is off. */
internal const val CALLED_OFF_THING =
    """(?:appointments?|booking|reservation|viewing|visit|check(?:-?up)?|test|fitting|""" +
        """consultation|clinic|tasting|interview|meeting|lesson|class(?:e)?|course|session|tour|table|trip|""" +
        """journey|flight|""" +
        """train|ticket|concert|show|performance|event|\p{L}{0,20}termin[es]?|besuch|besichtigung|""" +
        """gespräch|treffen|kontrolle|untersuchung|behandlung|sitzung|\p{L}{0,20}stunde|\p{L}{0,20}kurs[es]?|""" +
        """verkostung|weinprobe|dégustation|degustazione|""" +
        """führung|fahrt|flug|zug|\p{L}{0,12}tour(?:nee)?|lesung|vortrag|aufführung|""" +
        """premiere|festival|\p{L}{0,12}feier|""" +
        """party|reading|talk|lecture|gig|match|soirée|fête|conférence|serata|conferenza|festa|""" +
        """\p{L}{0,20}(?:buchung|reservierung|reise)|tisch|vorstellung|konzert|""" +
        """ausflug|spaziergang|walk|outing|balade|sortie|gita|\p{L}{0,8}essen|lunch|dinner|déjeuner|dîner|""" +
        """pranzo|cena|""" +
        """créneau|slot|rendez-vous|rdv|visite|séance|cours|leçon|entretien|contrôle|examen|atelier|réunion|voyage|""" +
        """vol|billet|spectacle|appuntamento|prenotazione|visita|lezione|corso|colloquio|incontro|""" +
        """riunione|controllo|esame|seduta|viaggio|volo|treno|biglietto|spettacolo|concerto|tavolo)""" +
        """(?:s|n|en)?(?![\p{L}])"""

internal val A_THING_OFF = foldedRegex("""(?<![\p{L}])$CALLED_OFF_THING""")
