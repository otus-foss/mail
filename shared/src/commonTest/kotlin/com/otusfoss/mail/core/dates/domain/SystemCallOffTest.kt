package com.otusfoss.mail.core.dates.domain

import kotlin.test.Test

/** What a ticket seller, a carrier or a house writes to take a visit back, and what leaves it. */
class SystemCallOffTest {
    @Test
    fun aServiceThatIsWithdrawnOrNotRunningTakesTheTripBack() =
        visitTakenBack(
            "The 07:42 service to Aveton on 3 February has been withdrawn.",
            "Die Fähre um 09:15 Uhr am 3. Februar fährt nicht.",
            "Le TER de 08h12 du 3 février est supprimé.",
            "La corsa del pullman di mercoledì 3 febbraio non sarà effettuata.",
        )

    @Test
    fun whatIsServedOnBoardOrAnotherOfTheServicesLeavesIt() =
        visitStays(
            "The catering service on the 07:42 train is withdrawn.",
            "Many sailings are not running on 3 February.",
            "The 10 bus is not running at the moment, so leave a bit more time.",
            "Votre ordonnance a été annulée car elle était en double.",
            "Lift service in the car park is suspended on 3 February.",
        )

    @Test
    fun aShowThatDoesNotTakePlaceIsNotOneThatStands() =
        visitTakenBack(
            "Das Konzert findet nicht statt.",
            "La soirée est annulée.",
            "Lo spettacolo non si terrà, è stato annullato.",
        )

    @Test
    fun aTableOrAPlaceGivenBackTakesTheVisitBack() =
        visitTakenBack(
            "I've let your Saturday table go, so nothing more for you to do.",
            "Ich habe euren Tisch abgesagt, ihr müsst nichts weiter tun.",
            "J'ai libéré ta place, tu n'as plus rien à faire.",
            "Il tavolo di domenica l'ho già disdetto io, Lei non deve fare altro.",
        )

    @Test
    fun anotherGuestOrAnExtraLeavesTheVisit() =
        visitStays(
            "Herr Tamm ist an dem Tag auf der Messe und muss leider absagen.",
            "I Conti purtroppo devono disdire perché Sara lavora.",
            "Les Martin ne pourront pas venir.",
            "Sadly the support band have had to cancel.",
            "Bei Gewitter müssen wir die Tour absagen.",
        )

    @Test
    fun aWholeDayCalledOffTakesTheVisitBack() =
        visitTakenBack(
            "Il dottore ha dovuto annullare la giornata di martedì.",
            "La dottoressa deve annullare tutti gli appuntamenti di martedì.",
            "Frau Dr. Conti hat den Dienstag leider absagen müssen.",
            "Malheureusement, le docteur a dû annuler la journée de mardi.",
        )

    @Test
    fun aBusOnTheWayThereAndAThingOnBoardLeaveTheVisit() =
        visitStays(
            "The number 10 bus is not running on Tuesday, so please allow extra time to get to us.",
            "Die S-Bahn fällt am 3. Februar aus, planen Sie für den Weg zu uns mehr Zeit ein.",
            "The buffet car is not running on your train on 3 February.",
            "La carrozza ristorante del suo treno del 3 febbraio è soppressa.",
        )

    @Test
    fun aRefundThatIsNotPaidIsNoSignOfTrouble() = visitStays("Die Buchungsgebühr können wir leider nicht erstatten.")

    @Test
    fun notToComeByCarAndAPhoneThatIsSuspendedLeaveTheVisit() =
        visitStays(
            "Kommen Sie nicht mit dem Auto, der Parkplatz ist geschlossen.",
            "Ne venez pas en voiture, le parking est fermé.",
            "Your mobile service has been suspended.",
            "Your service has been suspended.",
            "Your broadband service is suspended from 3 February.",
        )
}
