package com.otusfoss.mail.core.dates.domain

import kotlin.test.Test

/** Wordings that ask for money or a reply, and dates that ask for nothing. */
class AskedWordingDatesTest {
    @Test
    fun politeAndLaterFormsOfAskingCount() =
        check(
            tuesday(
                "French reminder",
                "Nous vous remercions de bien vouloir procéder au règlement avant le 25 janvier 2027.",
                "Due 2027-01-25",
            ),
            tuesday(
                "it stands for the charge",
                "The penalty charge is £70. It must be paid no later than 28 January 2027.",
                "Due 2027-01-28",
            ),
            tuesday(
                "it stands for nothing named",
                "Your parcel left today. It must be paid no later than 28 January 2027.",
            ),
            tuesday(
                "teilen ... mit",
                "Bitte teilen Sie uns den Zählerstand bis zum 24.01.2027 online oder per App mit.",
                "Due 2027-01-24",
            ),
            tuesday(
                "riconsegnare",
                "Vi chiediamo di riconsegnare l'autorizzazione firmata entro venerdì 22 gennaio.",
                "Due 2027-01-22",
            ),
            tuesday(
                "vi prego",
                "Vi prego di confermare la vostra presenza entro il 10 febbraio 2027.",
                "Due 2027-02-10",
            ),
            tuesday(
                "a form that is waited for",
                "To process your claim we need the completed form by 29 January 2027.",
                "Due 2027-01-29",
            ),
        )

    @Test
    fun surveysContestsGiftsAndVotesAskNothingOwed() =
        check(
            tuesday("survey", "Please complete our short survey by 31 January 2027."),
            tuesday("Umfrage", "Bitte füllen Sie die Umfrage bis 31. Januar 2027 aus."),
            tuesday("sondage", "Merci de répondre à notre sondage avant le 31 janvier 2027."),
            tuesday(
                "contest",
                "Schicken Sie uns Ihr schönstes Winterfoto bis 31. Januar 2027 und gewinnen Sie ein Velo.",
            ),
            tuesday("concours", "Envoyez votre photo avant le 31 janvier 2027 et gagnez un vélo."),
            tuesday("concorso", "Invia la tua foto entro il 31 gennaio 2027 e vinci una bicicletta."),
            tuesday("gift", "Melden Sie sich bis 31. Januar 2027 an und erhalten Sie CHF 50 geschenkt."),
            tuesday("donation", "Please send your donation by 31 January 2027 so we can feed the birds."),
            tuesday("vote", "Please submit your proxy vote by 5 February 2027."),
            tuesday("papers", "Please submit your abstract by 28 February 2027."),
        )

    @Test
    fun moneyThatComesToTheReaderAsksNothing() =
        check(
            tuesday("payout", "Sie erhalten die Zahlung bis 22. Januar 2027 auf Ihr Konto."),
            tuesday("accredito", "Riceverai il pagamento entro il 22 gennaio 2027."),
            tuesday("term deposit", "Festgeldanlage\nFälligkeit: 15.03.2027"),
            tuesday("dépôt", "Votre dépôt à terme\nÉchéance : 15 mars 2027"),
        )

    @Test
    fun whatIsSomebodyElsesAsksNothing() =
        check(
            tuesday(
                "copy of a reminder",
                "We've reminded Rivera Landscaping that invoice INV-104 is due on February 1, 2027.",
            ),
            tuesday(
                "task of another",
                "Sam Lee was assigned to this task.\nDue date: January 22, 2027",
                subject = "Sam was assigned to \"Update brochure\"",
            ),
        )
}
