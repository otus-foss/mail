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

    @Test
    fun whoComesToAShopForAThingOfTheirOwnHasAnAppointment() =
        check(
            tuesday("dress", "See you in our shop on Saturday 23 January at 11am to try on your dress.", ELEVEN),
            tuesday(
                "Rad",
                "Wir erwarten Sie am Samstag, 23. Januar um 11 Uhr im Laden zur Anprobe Ihres Rads.",
                ELEVEN,
            ),
            tuesday("robe", "Nous vous attendons samedi 23 janvier à 11h en magasin pour ajuster votre robe.", ELEVEN),
            tuesday("bici", "La aspettiamo sabato 23 gennaio alle 11 in negozio per la prova della sua bici.", ELEVEN),
            tuesday(
                "Brille",
                "Wir erwarten Sie am Samstag, 23. Januar um 11 Uhr zur Anprobe Ihrer neuen Brille.",
                ELEVEN,
            ),
            tuesday("gift", "See you in our store on Saturday 23 January at 11am to pick up your free gift."),
            tuesday("cadeau", "Nous vous attendons samedi 23 janvier à 11h en magasin pour vous offrir votre cadeau."),
            tuesday("saldi", "Vi aspettiamo sabato 23 gennaio alle 11 in negozio per i saldi e il vostro sconto."),
        )

    @Test
    fun whoIsPutDownForATastingKeepsItsDay() =
        check(
            tuesday(
                "Degustation",
                "Sie sind für die Degustation am Samstag, 23. Januar um 11 Uhr angemeldet. Wir erwarten Sie im Laden.",
                ELEVEN,
            ),
        )

    @Test
    fun anOccasionOpenToAllIsNoneEvenWhereNobodyIsSaidToWait() =
        check(
            tuesday(
                "webinar",
                "When: 29 January 2027 at 10:00\nFree entry for everyone.",
                subject = "Webinar invitation",
            ),
            tuesday("house", "When: 29 January 2027 at 10:00\nEveryone is welcome.", subject = "Open house invitation"),
            tuesday(
                "registered",
                "When: 23 January 2027 at 11:00\nFree entry for everyone.\nYou're registered.",
                ELEVEN,
                subject = "Webinar invitation",
            ),
        )
}
