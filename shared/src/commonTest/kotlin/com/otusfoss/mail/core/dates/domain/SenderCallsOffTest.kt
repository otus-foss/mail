package com.otusfoss.mail.core.dates.domain

import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** A later mail takes the visit back when the sender must call it off, cannot keep it, or says it had to go. */
class SenderCallsOffTest {
    private fun off(text: String) =
        withdrawals("Hello", listOf(text), LocalDate(2027, 1, 12)).any { it.kind == DateKind.Event }

    private fun takes(vararg texts: String) = texts.forEach { assertTrue(off(it), it) }

    private fun leaves(vararg texts: String) = texts.forEach { assertFalse(off(it), it) }

    @Test
    fun theSenderMustCallItOff() =
        takes(
            "We're sorry, but we need to cancel your appointment tomorrow.",
            "We are having to cancel your appointment because Dr Hill is ill.",
            "I'm afraid I must cancel our meeting tomorrow.",
            "Aus betrieblichen Gründen müssen wir Ihren Termin stornieren.",
            "Wir muessen Ihren Termin leider absagen.",
            "Wir sehen uns gezwungen, den Kurs abzusagen.",
            "Je dois annuler notre rendez-vous de demain, je suis malade.",
            "Nous sommes contraints d'annuler votre rendez-vous.",
            "Siamo costretti a disdire l'appuntamento.",
        )

    @Test
    fun theSenderCannotKeepIt() =
        takes(
            "We're unable to see you on 14 January after all.",
            "Sadly we cannot keep your appointment on 14 January.",
            "Leider können wir Ihren Termin am 14. Januar nicht wahrnehmen.",
            "Nous ne pouvons pas maintenir votre rendez-vous.",
            "Non possiamo rispettare l'appuntamento di venerdì.",
        )

    @Test
    fun theVisitHadToGo() =
        takes(
            "Your appointment has had to be cancelled.",
            "Die Sitzung musste abgesagt werden.",
            "Leider muss das Konzert ausfallen.",
            "Votre rendez-vous a dû être annulé.",
            "La visita deve essere annullata.",
            "Il concerto non potrà svolgersi.",
        )

    @Test
    fun theCancellationIsDone() =
        takes(
            "Your cancellation is confirmed. We hope to see you another time.",
            "Hiermit bestätigen wir die Absage Ihres Termins.",
            "Wir haben Ihren Termin wie gewünscht gelöscht.",
            "The show has been pushed back. We'll email the new date.",
        )

    @Test
    fun theReaderMayOrMustCancel() =
        leaves(
            "Si nous devons annuler votre rendez-vous, nous vous appellerons.",
            "Se non possiamo riceverla, la contatteremo.",
            "Should we have to cancel your flight, you are entitled to a refund.",
            "Müssen wir den Kurs absagen, informieren wir Sie.",
            "Wir müssen Sie bitten, den Termin rechtzeitig abzusagen.",
            "Der Termin muss abgesagt werden, wenn Sie verhindert sind.",
            "Ihr Termin muss spätestens am Vortag abgesagt werden.",
            "We cannot hold your booking without a deposit.",
        )

    @Test
    fun somethingElseIsMeantOrTheVisitStays() =
        leaves(
            "We had to cancel the 9am class, but your appointment is not affected.",
            "Wir müssen den Termin von Herrn Meier absagen.",
            "We are sorry that your last appointment had to be cancelled.",
            "We need to cancel appointments that are not confirmed.",
            "I need to move the sofa before your appointment.",
            "We can't see your payment for the booking yet.",
            "We cannot cancel your booking once it is paid.",
            "Wir haben Ihren Termin nicht gelöscht.",
        )

    @Test
    fun theOwnMailThatCallsItOffShowsNoDate() =
        check(
            DateCase("must", "Wir müssen Ihren Termin am 14. Januar absagen."),
            DateCase("cannot", "We are unable to see you on 14 January."),
        )
}
