package com.otusfoss.mail.core.dates.domain

import com.otusfoss.mail.core.text.overlappingWords

/** "is booked for" and its kin, which payments and deliveries say too. */
private val LOOSE = overlappingWords(listOf("is scheduled for", "is booked for", "is confirmed for"))

private val NAMED =
    overlappingWords(
        listOf("your appointment on", "your appointment is on", "appointment date", "reservation date") +
            listOf("travel date", "date of travel", "departure date", "event date") +
            listOf("reisedatum", "reisetermin", "veranstaltungsdatum") +
            listOf("rendez-vous est (?:confirmé|fixé|prévu) (?:le|au)", "date du rendez-vous", "date de voyage") +
            listOf("date du voyage", "date de départ") +
            listOf("data dell'appuntamento", "data del viaggio", "data di partenza"),
    )
private val WITH_COLON = overlappingWords(listOf("appointment", "termin", "rendez-vous", "appuntamento"))
private val LABELS = overlappingWords(listOf("anreise"))

/** Each pair is a phrase's two ends, with up to eight words between them. */
private val SPANS =
    listOf(
        listOf("your reservation", "your booking") to listOf("for", "on"),
        listOf("(?:ihr|ihre[mnr]?|dein|deine[mnr]?|unser|unsere[mnr]?) termin", "terminbestätigung") to listOf("am"),
        listOf("reservierung", "reservation") to listOf("am", "für"),
        listOf("(?:votre|ton) rendez-vous") to listOf("le"),
        listOf("réservation") to listOf("pour le"),
        listOf("(?:il )?(?:tuo|suo) appuntamento") to listOf("il", "del"),
        listOf("prenotazione") to listOf("per il"),
    ).map { (heads, tails) -> overlappingWords(heads) to overlappingWords(tails) }

/** With these between, the date is when someone booked or must pay, not when they come. */
private val NOT_THE_VISIT =
    Regex(
        """(?<![\p{L}])(?:made|created|placed|received|booked|requested|submitted|paid|payment|due|cancel\p{L}*|""" +
            """gemacht|erstellt|gebucht|eingegangen|erhalten|bezahlt|haben|hast|sie|vom|faite|effectuée|reçue|""" +
            """payée|effettuata|ricevuta|pagata|you)(?![\p{L}])""",
    )

/** The phrases on this line that an appointment's or a booking's day may follow. */
internal fun DateLine.eventCues(): List<Cue> =
    cues(DateKind.Event, NAMED) +
        cues(DateKind.Event, LOOSE, Need.Visit) +
        places(WITH_COLON).filter(::hasColonAfter).map { Cue(DateKind.Event, it) } +
        places(LABELS).filter(::isLabel).map { Cue(DateKind.Event, it) } +
        SPANS.flatMap { (head, tail) -> spanCues(DateKind.Event, head, tail, MOST_BETWEEN, NOT_THE_VISIT) }

private const val MOST_BETWEEN = 8
