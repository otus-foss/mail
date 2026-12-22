package com.otusfoss.mail.core.dates.domain

import com.otusfoss.mail.core.text.wholeWords

/*
 * "When:" says when anything happens, from a water cut to a sale. It gives a visit only where one is
 * named: in the subject, in the mail's first lines, or on the lines beside it.
 */

private val OCCASIONS =
    wholeWords(
        listOf(
            "appointments?",
            "bookings?",
            "booked",
            "reservations?",
            "reserved",
            "registration",
            "regist(?:ered|ering)",
        ) +
            listOf("events?", "class(?:es)?", "course", "lessons?", "sessions?", "meetings?", "interview") +
            listOf("webinar", "tickets?", "invitation", "invited", "consultation", "visit", "viewing", "tour") +
            listOf("workshop", "seminar", "rehearsal", "training", "check-?up", "\\p{L}{0,16}termin(?:s|es)?") +
            listOf("\\p{L}{0,12}buchung", "gebucht", "reservierung", "\\p{L}{0,12}anmeldung", "angemeldet") +
            listOf("\\p{L}{0,12}kurs", "veranstaltung", "einladung", "eingeladen", "sitzung", "besprechung") +
            listOf("\\p{L}{0,12}gespräch", "besuch", "\\p{L}{0,12}führung", "rendez-vous", "réservation") +
            listOf("inscription", "inscrite?", "cours", "atelier", "réunion", "entretien", "visite", "séance") +
            listOf("événement", "appuntamento", "prenotazione", "prenotat[oa]", "iscrizione", "iscritt[oa]") +
            listOf("corso", "lezione", "riunione", "colloquio", "invito", "visita", "evento", "incontro") +
            listOf("assembly", "agm", "convocation", "assemblée", "conviée?s?", "\\p{L}{0,12}versammlung") +
            listOf("elternabend", "assemblea", "convocazione", "convocat[oi]"),
    )

/** Whether a visit is named where a "When:" of [context] stands. */
internal fun speaksOfAnOccasion(context: SourceContext): Boolean =
    sequenceOf(context.subject, context.words.opening, context.near).any(OCCASIONS::containsMatchIn)
