package com.otusfoss.mail.core.dates.domain

import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals

/** A later mail of a conversation takes a date back where it may be gone, unless it says otherwise. */
class TakenBackInDoubtTest {
    @Test
    fun aSendersWordForCallingOffTakesTheVisitBackInAnyForm() =
        visitTakenBack(
            "A flood in the hall, so I need to postpone.",
            "Ich sage den Kurs ab, die Halle steht unter Wasser.",
            "Nous sommes au regret d'annuler votre soin.",
            "Vi ho spostati da martedì a mercoledì.",
            // A doubt with no new day: nobody can tell what holds.
            "I might have to move it, we will see.",
        )

    @Test
    fun theNounForDoingSomethingEarlyMovesNothing() {
        visitStays(
            "Je vous remercie d'avance.",
            "Nous vous demandons d'arriver dix minutes en avance.",
            "Je vous remercie par avance.",
        )
        visitTakenBack("Nous avons avancé votre rendez-vous.", "Votre rendez-vous a été avancé.")
    }

    @Test
    fun whatMayBeDoneToTheVisitIsNotDone() {
        visitStays(
            "Your booking is confirmed and can be cancelled online.",
            "Your booking is confirmed and can also be cancelled or moved online.",
            "Ihre Buchung ist bestätigt und kann online storniert werden.",
            "Votre réservation est confirmée et peut être annulée en ligne.",
            "La sua prenotazione è confermata e può essere annullata online.",
        )
        visitTakenBack("Your booking has been cancelled and can be rebooked online.")
    }

    @Test
    fun aRuleAnOfferADenialOrAQuestionLeavesIt() =
        visitStays(
            "Should we have to postpone, we ring you.",
            "Vous pouvez déplacer l'heure de votre visite en ligne.",
            "Wir müssen die Stunde zum Glück nicht absagen.",
            "Ha già annullato l'altra iscrizione?",
            "We never cancel for a bit of drizzle.",
        )

    @Test
    fun anotherThingCalledOffLeavesIt() =
        visitStays(
            "I have moved the piano to the back.",
            "Wir haben die Kellertür gestrichen, sie sieht gut aus.",
            "Nous avons reporté nos travaux à l'automne.",
            "Ho spostato i mobili per fare posto.",
            "We have cancelled the late fee as a gesture.",
            "Another patient has cancelled, so there is no rush.",
        )

    @Test
    fun aPrepositionNamesNoThing() =
        visitTakenBack(
            "I have cancelled it at our end.",
            "Leider wird aus unserem Ausflug nichts.",
        )

    @Test
    fun theReadersOwnStandingKeepsItAgainstACallOffWithoutADay() {
        visitStays(
            "The morning tour is called off. Your tour stays exactly as it was.",
            "Die Führung für Gruppen fällt aus. Für Ihre Buchung ändert sich nichts.",
            "Your sister has cancelled her lesson. I will still see you as planned.",
        )
        visitTakenBack(
            "Your lesson is cancelled. Your payment stays on your account.",
            "Your cancellation is confirmed. We hope to see you again.",
        )
    }

    @Test
    fun aMonthWithoutADayTakesOnlyThatMonthsVisit() {
        val back = withdrawals("Hello", listOf("Der alte Termin im September ist gelöscht."), ARRIVED_ON)

        assertEquals(listOf(9), back.map { it.month })
    }

    @Test
    fun aHolidayOrBadWeatherIsARule() =
        visitStays(
            "Während der Osterferien findet kein Unterricht statt.",
            "Nur bei Sturm müssten wir absagen.",
            "An Feiertagen fällt der Kurs aus.",
        )

    @Test
    fun aDayGivenUpForAnotherIsTakenBack() {
        val back =
            withdrawals("Hello", listOf("I have put you down for 18 February instead of 11 February."), ARRIVED_ON)

        assertEquals(listOf(LocalDate(2027, 2, 11)), back.map { it.day })
        visitStays("Bring cash instead of your card on 18 February.")
    }

    @Test
    fun aRebookedReaderKeepsTheNewConnectionOfThatDay() =
        check(
            mail(
                "Your journey",
                "Your 07:24 train is cancelled. We have rebooked you.\n\nDeparture: 19 February 2027, 06:58",
                "Event 2027-02-19 06:58",
            ),
        )

    private companion object {
        val ARRIVED_ON = LocalDate(2027, 1, 12)
    }

    @Test
    fun whatTheReaderMayCancelAndAFeeOrAnHourThatIsOffLeaveIt() =
        visitStays(
            "Ihre Buchung ist bezahlt und kann bis 48 Stunden vor Anreise kostenlos storniert werden.",
            "The late fee for your appointment has been cancelled.",
            "Sorry, we can't see you before noon.",
        )

    @Test
    fun aCancelledStayIsNoStayThatStays() =
        visitTakenBack(
            "Your stay on 12 March 2027 has been cancelled.",
            "Your stay from 12 to 15 March 2027 has been cancelled free of charge.",
        )
}
