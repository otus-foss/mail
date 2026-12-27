package com.otusfoss.mail.core.dates.domain

import kotlin.test.Test

/** A date is a visit's own only when the sentence says so. */
class VisitDatesTest {
    @Test
    fun whenItWasConfirmedIsNoVisit() =
        check(
            DateCase("confirmed on", "Your booking was confirmed on 20 January 2027."),
            DateCase("wurde bestätigt", "Ihr Termin wurde am 20.01.2027 bestätigt."),
            DateCase("received", "We have received your booking for 29 January."),
            DateCase("thank you", "Thank you for your booking on 20 January 2027."),
            DateCase("cancel", "To cancel your booking for 29 January, call us."),
            DateCase("wir halten", "Wir halten Ihren Termin am 29.01.2027 nur 24 Stunden frei."),
            DateCase("free until", "Your reservation is free of charge for changes on 29 January."),
            DateCase("bis", "Ihre Reservierung können Sie kostenlos bis am 29.01.2027 ändern."),
            DateCase(
                "confirmed for",
                "Your appointment was confirmed for 29 January at 3 pm.",
                "Event 2027-01-29 15:00",
            ),
        )

    @Test
    fun theOtherSentenceAboutCancelling() =
        check(
            DateCase(
                "French",
                "Votre rendez-vous est confirmé le 29 janvier 2027 à 14h30. " +
                    "Pour annuler votre rendez-vous, appelez avant le 27 janvier 2027.",
                "Event 2027-01-29 14:30",
            ),
            DateCase(
                "Italian",
                "Il suo appuntamento è confermato per il 29 gennaio 2027 alle 14:30. " +
                    "Per disdire l'appuntamento, chiami entro il 27 gennaio 2027.",
                "Event 2027-01-29 14:30",
            ),
        )

    @Test
    fun scheduledNeedsAVisit() =
        check(
            DateCase("maintenance", "Maintenance is scheduled for 29 January."),
            DateCase("deletion", "Your account is scheduled for 29 January to be deleted."),
            DateCase("autopay", "AutoPay is scheduled for 29 January."),
            DateCase("a sofa", "Your sofa is scheduled for 29 January."),
            DateCase("an order", "Your order is confirmed for 29 January."),
            DateCase("a consultation", "Your consultation is scheduled for 29 January.", "Event 2027-01-29"),
        )

    @Test
    fun commonWordings() =
        check(
            DateCase("with a name", "Your appointment with Dr Hill is on 29 January.", "Event 2027-01-29"),
            DateCase("you have", "You have an appointment on 29 January.", "Event 2027-01-29"),
            DateCase("scheduled", "Your appointment has been scheduled for 29 January.", "Event 2027-01-29"),
            DateCase("votre", "Votre rendez-vous du 29 janvier 2027.", "Event 2027-01-29"),
            DateCase("check-in", "Check-in: 29 January 2027", "Event 2027-01-29"),
            DateCase("online check-in", "Online check-in: 29 January 2027"),
            DateCase("Termin alone", "Termin\n29.01.2027, 10:00 Uhr", "Event 2027-01-29 10:00"),
            DateCase("your appointment alone", "Your appointment\n29 January 2027", "Event 2027-01-29"),
            DateCase("votre alone", "Votre rendez-vous :\n29/01/2027", "Event 2027-01-29"),
            DateCase("appuntamento alone", "Appuntamento\n29 gennaio 2027", "Event 2027-01-29"),
            DateCase(
                "arrival and departure",
                "Date d'arrivée : 29/01/2027\nDate de départ : 31/01/2027",
                "Event 2027-01-29",
            ),
        )

    @Test
    fun theHourOfACallIsNotTheVisits() =
        check(
            tuesday(
                "call us",
                "Your appointment is on 28 January 2027, please call us at 08:00 to confirm.",
                "Event 2027-01-28",
            ),
            tuesday(
                "anrufen",
                "Ihr Termin ist am 28. Januar 2027, bitte rufen Sie uns um 8 Uhr an.",
                "Event 2027-01-28",
            ),
        )
}
