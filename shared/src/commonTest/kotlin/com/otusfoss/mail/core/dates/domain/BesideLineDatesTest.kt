package com.otusfoss.mail.core.dates.domain

import kotlin.test.Test

private const val BOOKED = "Event 2027-01-23 14:00"

/** A line beside a booking hides nothing, and a booking that was never finished shows nothing. */
class BesideLineDatesTest {
    @Test
    fun replyTimesExtrasAndOptionsHideNoDate() =
        check(
            tuesday(
                "reply time",
                "Ihr Termin ist am Samstag, 23. Januar um 14:00 Uhr.\n" +
                    "Wir melden uns in der Regel innert zwei Arbeitstagen.",
                BOOKED,
            ),
            tuesday(
                "support act",
                "Your tickets for Saturday 23 January at 14:00 are confirmed.\nThe support act has had to cancel.",
                BOOKED,
            ),
            tuesday(
                "Vorgruppe",
                "Ihre Karten für Samstag, 23. Januar um 14:00 Uhr sind bestätigt.\nDie Vorgruppe fällt leider aus.",
                BOOKED,
            ),
            tuesday(
                "option",
                "Votre cours est confirmé pour le samedi 23 janvier à 14h00.\nL'option vestiaire a pris fin.",
                BOOKED,
            ),
        )

    @Test
    fun theThingItselfThatIsOffStillHidesItsDate() =
        check(
            tuesday("appointment", "Your appointment on Saturday 23 January at 14:00 has been cancelled."),
            tuesday("Termin", "Ihr Termin am Samstag, 23. Januar um 14:00 Uhr fällt leider aus."),
            tuesday("plan", "Your plan has ended. The class on Saturday 23 January at 14:00 is no longer yours."),
        )

    @Test
    fun anUnfinishedBookingIsNone() =
        check(
            tuesday("started", "You haven't finished your booking. The table on Saturday 23 January at 19:00 waits."),
            tuesday("Buchung", "Ihre Reservation ist noch nicht abgeschlossen: Samstag, 23. Januar um 19 Uhr."),
            tuesday("finalisé", "Vous n'avez pas finalisé votre réservation du samedi 23 janvier à 19h."),
            tuesday("completata", "La prenotazione per sabato 23 gennaio alle 19:00 non è ancora completata."),
        )

    @Test
    fun newsAboutAnothersRentIsNoBill() =
        check(
            tuesday("so you know", "Hi, just so you know, Nina's rent is due on 29 January and I will chase her."),
            tuesday("weisst", "Wie du weisst, ist Noras Miete bis 29. Januar fällig."),
            tuesday("sais", "Comme tu sais, le loyer de Hugo est à payer avant le 29 janvier."),
            tuesday("sai", "Come sai, l'affitto di Elsa va pagato entro il 29 gennaio."),
            tuesday("yours", "Just so you know, your rent is due on 29 January.", "Due 2027-01-29"),
            tuesday("asked", "Noras Miete ist bis 29. Januar fällig, bitte überweise du sie.", "Due 2027-01-29"),
        )

    @Test
    fun anothersBillIsNoneAndTheReadersIsDue() =
        check(
            tuesday("Jonas", "Jonas's rent is due on 29 January."),
            tuesday("Manon", "Le loyer de Manon est à verser avant le 29 janvier."),
            tuesday("Felix", "Die Miete von Felix ist bis 29. Januar fällig."),
            tuesday("Chiara", "L'affitto di Chiara scade il 29 gennaio."),
            tuesday("yours", "Your rent is due on 29 January.", "Due 2027-01-29"),
            tuesday("votre", "Votre loyer est à payer avant le 29 janvier.", "Due 2027-01-29"),
            tuesday("Ihre", "Ihre Miete ist bis 29. Januar fällig.", "Due 2027-01-29"),
        )
}
