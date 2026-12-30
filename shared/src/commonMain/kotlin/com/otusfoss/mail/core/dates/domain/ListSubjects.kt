package com.otusfoss.mail.core.dates.domain

import com.otusfoss.mail.core.text.wholeWords

/**
 * Whether a mailing list's mail with [subject] is worth reading: its words count only under a subject
 * that speaks of a bill or a plan, a ticket shop's booking data comes under one about a booking, and
 * a mail that calls an event off or moves it takes its date back.
 */
fun listSubjectMayGiveDates(subject: String): Boolean {
    val title = headingLines(subject).title
    return LIST_TOPIC.containsMatchIn(title) ||
        BOOKED_TOPIC.containsMatchIn(title) ||
        callsOff(title) ||
        ALSO_CALLED_OFF.containsMatchIn(title)
}

/** What the subject of a mail with booking data speaks of; it says nothing about whether a date counts. */
private val BOOKED_TOPIC =
    wholeWords(
        listOf("\\p{L}{0,20}tickets?", "bookings?", "booked", "reservations?", "reserved", "itinerary", "flights?") +
            listOf("trips?", "journey", "boarding", "check-?in", "appointments?", "stay", "confirmation", "confirmed") +
            listOf("\\p{L}{0,20}buchung(?:en)?", "gebucht", "\\p{L}{0,20}reservierung", "\\p{L}{0,20}bestätigung") +
            listOf("bestätigt", "\\p{L}{0,20}reise", "\\p{L}{0,20}flug", "\\p{L}{0,20}fahrt", "\\p{L}{0,20}termin") +
            listOf("aufenthalt", "billets?", "réservations?", "réservée?", "voyage", "vol", "séjour", "rendez-vous") +
            listOf("confirmée?", "bigliett[oi]", "prenotazion[ei]", "prenotat[oa]", "viaggio", "volo", "soggiorno") +
            listOf("appuntamento", "conferma", "confermat[oa]"),
    )

/** Forms that [callsOff] leaves out, which a subject about a whole event often has. */
private val ALSO_CALLED_OFF =
    wholeWords(
        listOf("called off", "abgesagte[nrs]?", "verlegt", "\\p{L}{0,12}verlegung", "entfällt", "fällt aus") +
            listOf("annulée?s", "reportée?s", "déplacée?s?", "annullat[ie]", "cancellat[aeio]", "rinviat[ie]") +
            listOf("spostat[ie]", "posticipat[aeio]", "disdett[aeio]"),
    )
