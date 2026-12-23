package com.otusfoss.mail.core.dates.domain

import kotlin.test.Test

private const val ELEVEN = "Event 2027-01-23 11:00"

/** A shop that waits for whoever comes is no get-together, and its date is nobody's. */
class PublicOccasionDatesTest {
    @Test
    fun openingsSalesOpenDaysAndStandsAreNone() =
        check(
            tuesday("Neueröffnung", "Wir erwarten dich am Samstag, 23. Januar um 11 Uhr zur Neueröffnung."),
            tuesday("Filiale", "Wir erwarten dich am Samstag, 23. Januar um 11 Uhr in unserer Filiale."),
            tuesday("launch", "We're expecting you on Saturday 23 January at 11am for the launch of our new store."),
            tuesday("vente", "Nous vous attendons le samedi 23 janvier à 11h à notre vente privée."),
            tuesday("primi", "Ti aspettiamo sabato 23 gennaio alle 11:00. Un omaggio per i primi 50 clienti qui."),
            tuesday(
                "negozio",
                "Ti aspettiamo sabato 23 gennaio per l'apertura del nuovo negozio.",
                subject = "Ti aspettiamo in negozio",
            ),
            tuesday("sale", "Our sale is still on for Saturday 23 January at 10am."),
            tuesday("Stand", "Wir freuen uns auf Sie am Samstag, 23. Januar um 11 Uhr an unserem Stand."),
            tuesday("open", "We look forward to seeing you at our open day on Saturday 23 January at 11am."),
        )

    @Test
    fun aHomeAndTheReadersOwnBookingKeepTheirDay() =
        check(
            tuesday(
                "shop",
                "We're still on for Saturday 23 January at 11am. I'll pick up wine at the shop.",
                ELEVEN,
            ),
            tuesday(
                "maison",
                "On vous attend samedi 23 janvier à 11h à la maison, je passe au magasin avant.",
                ELEVEN,
            ),
            tuesday(
                "Termin",
                "Ihr Termin ist am Samstag, 23. Januar um 11 Uhr. Wir freuen uns auf Sie in unserer neuen Filiale.",
                ELEVEN,
            ),
            tuesday(
                "registered",
                "You're registered for our webinar. We look forward to seeing you on Saturday 23 January at 11am.",
                ELEVEN,
            ),
        )
}
