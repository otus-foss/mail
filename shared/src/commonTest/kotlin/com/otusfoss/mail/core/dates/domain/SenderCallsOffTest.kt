package com.otusfoss.mail.core.dates.domain

import kotlin.test.Test

/** A later mail takes the visit back when the sender must call it off, cannot keep it, or says it had to go. */
class SenderCallsOffTest {
    @Test
    fun theSenderMustCallItOff() =
        visitTakenBack(
            "We're sorry, but we need to cancel your appointment tomorrow.",
            "We are having to cancel your appointment because Dr Hill is ill.",
            "I'm afraid I must cancel our meeting tomorrow.",
            "Aus betrieblichen Gründen müssen wir Ihren Termin stornieren.",
            "Wir muessen Ihren Termin leider absagen.",
            "Wir sehen uns gezwungen, den Kurs abzusagen.",
            "Je dois annuler notre rendez-vous de demain, je suis malade.",
            "Nous sommes contraints d'annuler votre rendez-vous.",
            "Siamo costretti a disdire l'appuntamento.",
            "We've had to postpone Thursday's workshop.",
            "I'm really sorry but something's come up and I have to cancel. Speak soon.",
        )

    @Test
    fun theSenderCannotKeepIt() =
        visitTakenBack(
            "We're unable to see you on 14 January after all.",
            "Sadly we cannot keep your appointment on 14 January.",
            "Leider können wir Ihren Termin am 14. Januar nicht wahrnehmen.",
            "Nous ne pouvons pas maintenir votre rendez-vous.",
            "Non possiamo rispettare l'appuntamento di venerdì.",
        )

    @Test
    fun theDayTheyCannotKeepIsWritten() =
        visitTakenBack(
            "Am 14. Januar können wir leider doch nicht zu Ihnen kommen.",
            "Le technicien ne pourra pas passer chez vous le 14 janvier.",
            "Il 14 gennaio non riusciamo a venire da lei.",
            "Nobody will be coming on 14 January.",
            "Due to the snow all lessons on 14 January are cancelled.",
        )

    @Test
    fun onlyTheHourOrTheWayIsNotKept() =
        visitStays(
            "Am 14. Januar können wir leider nicht vor 14 Uhr zu Ihnen kommen.",
            "Mercoledì 14 gennaio non posso venire in macchina.",
        )

    @Test
    fun theVisitHadToGo() =
        visitTakenBack(
            "Your appointment has had to be cancelled.",
            "Die Sitzung musste abgesagt werden.",
            "Leider muss das Konzert ausfallen.",
            "Votre rendez-vous a dû être annulé.",
            "La visita deve essere annullata.",
            "Il concerto non potrà svolgersi.",
            "Hi all, no class tomorrow, I've lost my voice!",
            "Domani la lezione è sospesa, l'insegnante è ammalata.",
            "Wir haben die Probefahrt am Donnerstag gestrichen, das Fahrzeug ist bereits verkauft.",
        )

    @Test
    fun theCancellationIsDone() =
        visitTakenBack(
            "Your cancellation is confirmed. We hope to see you another time.",
            "Hiermit bestätigen wir die Absage Ihres Termins.",
            "Wir haben Ihren Termin wie gewünscht gelöscht.",
            "The show has been pushed back. We'll email the new date.",
        )

    @Test
    fun theReaderMayOrMustCancel() =
        visitStays(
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
        visitStays(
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
