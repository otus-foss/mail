package com.otusfoss.mail.core.dates.domain

import kotlin.test.Test

/** What is called off is not always the reader's visit. */
class AnotherVisitTest {
    @Test
    fun anOlderVisitWasCalledOff() =
        visitStays(
            "Last Tuesday's class was cancelled, but we're back this week. See you Thursday!",
            "Votre dernier rendez-vous ayant été annulé, en voici un nouveau.",
            "La sua ultima prenotazione è stata annullata, ecco quella nuova.",
        )

    @Test
    fun theLastClassOnANamedDayIsThatDaysClass() {
        visitTakenBack(
            "Your last class on 28 January has been cancelled.",
            "Your last class on January 28 has been cancelled.",
            "Ihr letzter Termin am Donnerstag, 28. Januar wurde abgesagt.",
        )
        check(DateCase("last class", "Your class is on 29 January. Your last class on 29 January has been cancelled."))
    }

    @Test
    fun somebodyElsesVisitWasCalledOff() =
        visitStays(
            "Le rendez-vous de Madame Petit est annulé, vous passerez donc en premier.",
            "I had to cancel my dentist appointment to make yours!",
            "Another client has cancelled, so we could see you earlier tomorrow if you like.",
        )

    @Test
    fun theSendersTrainIsNotTheVisit() {
        visitStays("My train is cancelled, so I may be five minutes late for our meeting tomorrow.")
        visitTakenBack("Ich muss Ihnen für morgen leider absagen, mein Zug fährt nicht.")
    }

    @Test
    fun anotherRoomLeavesTheDay() =
        visitStays(
            "We have moved your appointment to a bigger room.",
            "Your class has moved to Studio 2.",
            "Ihr Termin wurde in einen anderen Raum verlegt.",
            "La lezione è stata spostata nell'aula 4.",
        )

    @Test
    fun theSentenceSaysTheVisitStays() =
        visitStays(
            "Die Mittagspause müssen wir morgen verschieben, Ihr Termin um 11 Uhr bleibt.",
            "La réunion du personnel est reportée, cela ne change rien à votre rendez-vous.",
            "We need to reschedule the staff meeting but your appointment is unchanged.",
        )

    @Test
    fun aNeighboursVisitLeavesTheReadersButAFireNextDoorDoesNot() {
        visitStays("The visit next door is cancelled.", "Der Termin im Nachbarhaus fällt aus.")
        visitTakenBack(
            "Your appointment on 28 January is cancelled because of the fire next door.",
            "Wegen eines Brandes im Nachbarhaus fällt Ihr Termin am 28. Januar aus.",
        )
    }

    @Test
    fun theReadersOwnRequestIsOnlyTheReason() =
        visitTakenBack(
            "Suite à votre demande de ce matin, votre rendez-vous du 28 janvier est annulé.",
            "Come da sua richiesta di oggi abbiamo annullato il suo appuntamento.",
        )
}
