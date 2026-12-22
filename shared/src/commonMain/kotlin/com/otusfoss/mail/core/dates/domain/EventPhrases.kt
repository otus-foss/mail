package com.otusfoss.mail.core.dates.domain

import com.otusfoss.mail.core.text.overlappingWords
import com.otusfoss.mail.core.text.wholeWords

/** "is booked for" and its kin, which payments and deliveries say too. */
private val LOOSE = overlappingWords(listOf("is scheduled for", "is booked for", "is confirmed for"))

private val NAMED =
    overlappingWords(
        listOf("your appointment on", "your appointment is on", "appointment date", "reservation date") +
            listOf("you have an appointment on", "votre rendez-vous du", "arrival date", "date d'arrivée") +
            listOf("data di arrivo") +
            listOf("travel date", "date of travel", "departure date", "event date") +
            listOf("reisedatum", "reisetermin", "veranstaltungsdatum") +
            listOf("rendez-vous est (?:confirmé|fixé|prévu) (?:le|au)", "date du rendez-vous", "date de voyage") +
            listOf("date du voyage", "date de départ") +
            listOf("data dell'appuntamento", "data del viaggio", "data di partenza"),
    )
private val WITH_COLON = overlappingWords(listOf("appointment", "termin", "rendez-vous", "appuntamento"))
private val LABELS = overlappingWords(listOf("anreise"))
private val CHECK_IN = overlappingWords(listOf("check-in"))

/** A line of its own that heads the date under it. */
private val HEADINGS = setOf("termin", "your appointment", "votre rendez-vous", "appuntamento")

/** Each pair is a phrase's two ends, with up to eight words between them. */
private val SPANS =
    listOf(
        listOf("your reservation", "your booking") to listOf("for", "on"),
        listOf("your appointment") to listOf("for", "on"),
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
            """payée|effettuata|ricevuta|pagata|you|request|until|bis|avant|entro|free of charge|kostenlos|""" +
            """gratuit|gratuite)(?![\p{L}])""",
    )

/** Before a phrase these make its date about something else than the visit. */
private val ABOUT_A_CHANGE =
    wholeWords(
        listOf("received", "thank you for", "cancel(?:ling|ing)?", "change", "changing", "annuler", "modifier") +
            listOf("spostare", "disdire", "wir halten", "absagen", "verschieben", "ändern", "stornieren"),
    )

/** The phrases on this line that an appointment's or a booking's day may follow. */
internal fun DateLine.eventCues(): List<Cue> =
    (
        cues(DateKind.Event, NAMED) +
            cues(DateKind.Event, LOOSE, Need.Visit) +
            places(WITH_COLON).filter(::hasColonAfter).map { Cue(DateKind.Event, it) } +
            places(LABELS).filter(::isLabel).map { Cue(DateKind.Event, it) } +
            places(CHECK_IN).filter(::isArrival).map { Cue(DateKind.Event, it) } +
            SPANS.flatMap { (head, tail) -> spanCues(DateKind.Event, head, tail, MOST_BETWEEN, NOT_THE_VISIT) }
    ).filterNot { followsAChange(it.range) }

/** The cue of this line when all it says is a heading for the date under it. */
internal fun DateLine.headingCues(): List<Cue> =
    listOf(folded.trim(' ', ':'))
        .filter { it in HEADINGS }
        .map { Cue(DateKind.Event, folded.indexOf(it) until folded.indexOf(it) + it.length) }

/** Whether "Check-in" labels an arrival, not the day online check-in opens. */
private fun DateLine.isArrival(range: IntRange): Boolean =
    hasColonAfter(range) && !folded.substring(0, range.first).endsWith("online ")

private fun DateLine.followsAChange(range: IntRange): Boolean =
    ABOUT_A_CHANGE.containsMatchIn(folded.substring(sentence(range).first, range.first))

private const val MOST_BETWEEN = 8
