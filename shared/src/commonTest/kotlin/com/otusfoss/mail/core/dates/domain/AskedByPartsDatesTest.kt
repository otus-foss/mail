package com.otusfoss.mail.core.dates.domain

import kotlin.test.Test

private const val DUE = "Due 2027-01-29"

/** Asks read by their parts: who is asked, the act, and the limit. */
class AskedByPartsDatesTest {
    @Test
    fun whoAsksWhomAndToStandsForEveryAsker() =
        check(
            tuesday("chiedo", "Le chiedo cortesemente di effettuare il bonifico entro il 29 gennaio.", DUE),
            tuesday("invitons", "Nous vous invitons à nous la retourner avant le 29 janvier.", DUE),
            tuesday("grateful", "We'd be grateful if you could settle it by 29 January.", DUE),
        )

    @Test
    fun aDayUntilWhichAsksOnlyAfterAnAct() =
        check(
            tuesday("régler", "Merci de bien vouloir la régler jusqu'au 29 janvier 2027.", DUE),
            tuesday("patienter", "Merci de patienter jusqu'au 29 janvier 2027."),
        )

    @Test
    fun whatIsLeftToPayOrToHandInIsOwed() =
        check(
            tuesday("reste", "Il reste CHF 40.00 par enfant à payer, d'ici au 29 janvier.", DUE),
            tuesday("sum", "That makes £40 for February, due on 29 January.", DUE),
            tuesday("dossier", "Le dossier complet est à déposer au plus tard le 29 janvier.", DUE),
            tuesday("clitic", "Compilate il modulo e consegnatelo in segreteria entro il 29 gennaio.", DUE),
        )

    @Test
    fun aQuestionnaireToHandBackIsAFormAndASurveyIsNot() =
        check(
            tuesday("form", "Bitte füllen Sie den Fragebogen aus und geben Sie ihn bis 29. Januar bei uns ab.", DUE),
            tuesday("opinion", "Ihre Meinung zählt: Geben Sie den Fragebogen bis 29. Januar bei uns ab."),
            tuesday("survey", "Compili il questionario di gradimento entro il 29 gennaio e vinca un buono."),
        )

    @Test
    fun aMonthThatStartsLikeANoDeniesNothing() =
        check(tuesday("november", "Please pay it by Friday 19 November 2027.", "Due 2027-11-19"))
}
