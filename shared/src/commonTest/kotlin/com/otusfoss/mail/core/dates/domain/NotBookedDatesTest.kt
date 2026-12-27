package com.otusfoss.mail.core.dates.domain

import kotlin.test.Test

private const val VISIT = "Your appointment is on 29 January at 10:00."
private const val VISITED = "Event 2027-01-29 10:00"

/** A request, an offer or a booking left unfinished is no visit yet. */
class NotBookedDatesTest {
    private fun open(vararg sentences: String) = check(*sentences.map { tuesday(it, "$VISIT\n$it") }.toTypedArray())

    private fun headed(vararg subjects: String) =
        check(*subjects.map { tuesday(it, VISIT, subject = it) }.toTypedArray())

    private fun booked(vararg sentences: String) =
        check(*sentences.map { tuesday(it, "$VISIT\n$it", VISITED) }.toTypedArray())

    @Test
    fun aHeadingThatAsksOrOffersGivesNoEvent() =
        headed(
            "Your booking request",
            "Flight price alert",
            "Complete your booking",
            "Unser Angebot",
            "Ihre Offerte",
            "Terminvorschlag",
            "Ihre Terminanfrage",
            "Votre devis",
            "Demande de réservation",
            "Preventivo",
            "Richiesta di prenotazione",
        )

    @Test
    fun aBookingThatStillWaitsGivesNoEvent() =
        open(
            "We have received your booking request.",
            "Thank you for your reservation request, we will get back to you.",
            "Complete your booking within 20 minutes.",
            "Your booking is awaiting confirmation.",
            "Wir haben Ihre Anfrage erhalten und melden uns bei Ihnen.",
            "Passt Ihnen dieser Termin?",
            "Nous reviendrons vers vous.",
            "Vous trouverez ci-dessous, voici notre devis.",
            "Abbiamo ricevuto la tua richiesta.",
            "Le faremo sapere.",
            "Would that time work for you?",
        )

    @Test
    fun aConfirmedBookingKeepsItsDayBesideAnOffer() =
        booked(
            "Your booking is confirmed. Complete your booking of the spa online.",
            "Your reservation is confirmed, and here is our offer for the spa.",
            "We offer late check-out. Special offer: two nights for one.",
            "Angebot der Woche: Sauna.",
            "If you have questions, we will get back to you.",
            "Passt Ihnen der Termin nicht, rufen Sie uns an.",
            "Sollten Sie verhindert sein, melden wir uns mit einem neuen Vorschlag.",
        )

    @Test
    fun anAppointmentAboutAnOfferIsAnAppointment() = booked("Please bring the quote with you.")

    @Test
    fun aProposedNewVisitWaitsForItsYes() =
        check(
            mail("Visit postponed", "Proposed new visit: 19 March 2027 at 10:00. Please confirm."),
            mail("Visit postponed", "New visit: 19 March 2027 at 10:00.", "Event 2027-03-19 10:00"),
        )

    @Test
    fun aVisitThatIsDeniedOrInDoubtIsNone() =
        check(
            mail("Clinic", "You have no appointment on 29 January 2027."),
            mail("Clinic", "You have a tentative appointment on 29 January 2027."),
            mail("Clinic", "You have a dental appointment on 29 January 2027.", "Event 2027-01-29"),
            mail("Praxis", "Sie haben keinen Termin am 29.01.2027."),
        )

    @Test
    fun newsOfOtherThingsLeavesAStatedAppointment() =
        check(
            tuesday(
                "results",
                "Your appointment is on 29 January at 10:00. We will be in touch with the results afterwards.",
                VISITED,
            ),
            tuesday("thanks", "Thank you for your request. $VISIT", VISITED),
            tuesday(
                "welcomed",
                "Danke für Ihre Terminanfrage. Wir erwarten Sie am 29. Januar 2027 um 10:00 Uhr.",
                VISITED,
            ),
            tuesday(
                "entered",
                "Vielen Dank für Ihre Anfrage. Wir haben für Sie einen Termin am 29. Januar 2027 um 10:00 Uhr eingetragen.",
                VISITED,
            ),
            tuesday("no day stated", "Thank you for your request. We could do 29 January 2027 at 10:00."),
            tuesday("to confirm", "$VISIT We will be in touch with a confirmation."),
        )
}
