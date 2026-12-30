package com.otusfoss.mail.core.dates.domain

import kotlin.test.Test

private const val DUE = "Due 2027-03-15"

/** Bills and forms as offices write them. */
class OfficeBillDatesTest {
    @Test
    fun theFirstOfTwoInstalmentsCounts() =
        check(
            tuesday(
                "rata",
                "Prima rata: 97,00 euro, scadenza 15 marzo 2027\nSeconda rata: 97,00 euro, scadenza 15 giugno 2027",
                DUE,
            ),
            tuesday(
                "rate",
                "Erste Rate: CHF 100, zahlbar bis 15. März 2027. Zweite Rate: CHF 100, zahlbar bis 30. Juni 2027.",
                DUE,
            ),
        )

    @Test
    fun aDayFixedForTheReadersPaperIsDue() =
        check(
            tuesday("french", "Le délai pour déposer votre déclaration est fixé au 15 mars 2027.", DUE),
            tuesday("form", "La date limite pour envoyer le formulaire est fixée au 15 mars 2027.", DUE),
            tuesday(
                "italian",
                "Il termine per presentare la dichiarazione è fissato all'11 febbraio 2027.",
                "Due 2027-02-11",
            ),
            tuesday("module", "La scadenza per inviare il modulo è fissata al 15 marzo 2027.", DUE),
            tuesday("make", "Faites votre déclaration en ligne avant le 15 mars 2027.", DUE),
        )

    @Test
    fun aQuestionnaireSentBackIsAForm() =
        check(
            mail(
                "Fragebogen zu Ihrem Unfall",
                "Bitte füllen Sie den Fragebogen aus oder senden Sie ihn uns bis zum 15. März 2027 zurück.",
                DUE,
            ),
        )

    @Test
    fun whatIsForAnybodyIsNone() =
        check(
            tuesday("contest", "Le délai pour déposer sa candidature au concours est fixé au 15 mars 2027."),
            tuesday("offers", "La scadenza per presentare le offerte è fissata al 15 marzo 2027."),
            tuesday("shop", "Faites vos achats avant le 15 mars 2027."),
            mail("Umfrage", "Wie zufrieden sind Sie? Senden Sie uns den Fragebogen bis zum 15. März 2027 zurück."),
        )
}
