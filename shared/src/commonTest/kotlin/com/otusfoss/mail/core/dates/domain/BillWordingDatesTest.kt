package com.otusfoss.mail.core.dates.domain

import kotlin.test.Test

private const val DUE = "Due 2027-01-29"
private const val TRIAL = "TrialEnd 2027-01-29"
private const val RENEWS = "Renewal 2027-02-20"

/** Wording for bills, forms, trials and renewals that large senders use. */
class BillWordingDatesTest {
    @Test
    fun aTrialNamedByItsProduct() =
        check(
            tuesday("Testphase", "Deine kostenlose Testphase von Planwerk endet am 29. Januar 2027.", TRIAL),
            tuesday("essai", "Votre essai gratuit de Planwise se termine le 29 janvier 2027.", TRIAL),
            tuesday("prova", "La tua prova gratuita di Planwise termina il 29 gennaio 2027.", TRIAL),
        )

    @Test
    fun renewals() =
        check(
            tuesday("due for", "Your policy is due for renewal on 20 February 2027.", RENEWS),
            tuesday("steht an", "Dein Abo steht am 20. Februar 2027 zur Verlängerung an.", RENEWS),
            tuesday(
                "échéance",
                "Votre contrat arrive à échéance de renouvellement le 20 février 2027.",
                RENEWS,
            ),
        )

    @Test
    fun askingForAFormOrAnAnswer() =
        check(
            tuesday("let me know", "Please let me know by 29 January.", DUE),
            tuesday("fill in", "Please fill in the form by 29 January.", DUE),
            tuesday("ausfüllen", "Bitte füllen Sie das Formular bis 29. Januar aus.", DUE),
            tuesday("Bescheid", "Gebt mir bis 29. Januar Bescheid.", DUE),
            tuesday("überweist", "Bitte überweist den Beitrag bis 29. Januar.", DUE),
            tuesday("inviarci", "La preghiamo di inviarci il modulo entro il 29 gennaio.", DUE),
            tuesday("déposée", "Votre déclaration doit être déposée d'ici au 29 janvier 2027.", DUE),
            tuesday("Rückgabe", "Ausgeliehen: Der Atlas\nRückgabe bis 29.01.2027", DUE),
        )

    @Test
    fun deadlines() =
        check(
            tuesday("enroll", "The deadline to enroll is January 29, 2027.", DUE),
            tuesday("until", "You have until 29 January 2027 to return the form.", DUE),
            tuesday("claim", "You have until 29 January 2027 to claim your reward."),
            tuesday("Échéance", "Échéance : 29 janvier 2027", DUE),
            tuesday("permit", "Permis de conduire\nÉchéance : 29 janvier 2027", subject = "Votre permis"),
        )

    @Test
    fun aLibrarysListOfLoans() =
        check(
            tuesday(
                "earliest of the loans",
                "Books on loan:\nThe Lantern. Due date: 29 January 2027\nThe Atlas. Due date: 3 February 2027",
                DUE,
            ),
            tuesday("two bills", "Due date: 29 January 2027\nDue date: 3 February 2027"),
        )
}
