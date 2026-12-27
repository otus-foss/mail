package com.otusfoss.mail.core.dates.domain

import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** A deadline for a paper goes when the paper came, is not needed, or its request is void. */
class PaperSettledTest {
    @Test
    fun aPaperThatCameInTakesTheDeadlineBack() =
        deadlineTakenBack(
            "Your completed booking form arrived safely, thank you.",
            "Eure Einverständniserklärung liegt uns inzwischen vor.",
            "Votre attestation nous est bien parvenue.",
            "La sua domanda ci è arrivata, grazie.",
        )

    @Test
    fun aPaperNoLongerNeededTakesItBack() =
        deadlineTakenBack(
            "There is nothing for you to send in.",
            "Wir haben nun alles beisammen.",
            "Vous n'avez plus rien à nous rendre.",
            "Il modulo non serve più.",
        )

    @Test
    fun aMessageThatIsVoidTakesItBack() =
        deadlineTakenBack(
            "Please ignore my message about the consent form.",
            "Bitte betrachten Sie mein Schreiben von letzter Woche als gegenstandslos.",
            "Ne tenez pas compte de mon message de mardi.",
        )

    @Test
    fun aPaperThatStillLacksSomethingStaysDue() =
        deadlineStays(
            "We have received your form, but page two is missing.",
            "Sie brauchen uns das Formular nicht per Post zu schicken, eine Mail genügt.",
            "Vous recevrez le formulaire par courrier.",
            "Non abbiamo ancora ricevuto il modulo.",
            "Please ignore my message about the parking.",
        )

    @Test
    fun allOfThemBeingInTakesItBack() =
        deadlineTakenBack(
            "Thank you all, every form is now in.",
            "Alle Formulare sind da, es fehlt keines mehr.",
        )

    @Test
    fun othersFormsAndWhatIsNoPaperLeaveIt() =
        deadlineStays(
            "We've received lots of forms already.",
            "Nous avons déjà reçu beaucoup de formulaires.",
            "No need to send a packed lunch, the museum has a café.",
            "There is no need to send anything to eat.",
        )

    @Test
    fun aSumInThePlaceOfPaymentTakesTheBillBack() =
        deadlineTakenBack(
            "Just checked the bank and your £185.70 landed on Saturday.",
            "Deine 85,50 € sind heute bei uns angekommen.",
            "Vos 120 € sont bien arrivés.",
            "I suoi 96,00 € sono arrivati ieri.",
        )

    @Test
    fun nothingOwedTakesTheBillBack() =
        deadlineTakenBack(
            "You're all paid up.",
            "Du schuldest uns nichts mehr.",
            "Vous ne me devez rien.",
            "Per la fattura 318 non ci deve più nulla.",
            "Abbiamo emesso una nota di credito per l'intero importo.",
        )

    @Test
    fun aPartAnotherThingOrNothingToDoWithoutMoneyLeavesIt() =
        deadlineStays(
            "You don't owe us anything for the materials, the labour is on the invoice.",
            "There is nothing further to pay for January.",
            "Non ci deve nulla in più.",
            "I've let your table go, nothing more for you to do.",
        )

    @Test
    fun aPaperAskedForAgainStaysDue() =
        deadlineStays(
            "No need to send the form. Please upload it instead.",
            "We received your form. Please sign it and send it back.",
        )

    @Test
    fun thanksInAdvanceAWishOrAQuestionIsNoPaperThatCame() =
        deadlineStays(
            "Just a reminder about the trip. Thank you in advance for returning the form.",
            "We received your question about the form.",
            "Thank you for your question about the form.",
            "Please make sure we have received your form.",
            "We received no forms from you.",
            "Danke im Voraus für das Formular.",
            "Grazie in anticipo per il modulo.",
        )

    @Test
    fun dontIgnoreKeepsTheDeadline() =
        deadlineStays(
            "Please don't ignore this invoice.",
            "Don't ignore my message about the form.",
            "Don't throw away this invoice.",
        )

    @Test
    fun aFormThatCameInPaysNoFee() {
        val receipt = withdrawals("Hello", listOf("Thank you, we have received your registration form."), ARRIVED_ON)

        fun covers(older: String) =
            findWrittenDates(DateMail("Course", listOf(older), ARRIVED_ON)).single().let { date ->
                receipt.any { it.covers(date) }
            }

        assertFalse(covers("The course fee of £60.00 is due by 29 January 2027."))
        assertTrue(covers("Please return the form by 29 January 2027."))
    }

    private fun takesItBack(text: String): Boolean =
        withdrawals("Hello", listOf(text), ARRIVED_ON).any { it.kind == DateKind.Due }

    private fun deadlineTakenBack(vararg texts: String) = texts.forEach { assertTrue(takesItBack(it), it) }

    private fun deadlineStays(vararg texts: String) = texts.forEach { assertFalse(takesItBack(it), it) }

    private companion object {
        val ARRIVED_ON = LocalDate(2027, 1, 12)
    }
}
