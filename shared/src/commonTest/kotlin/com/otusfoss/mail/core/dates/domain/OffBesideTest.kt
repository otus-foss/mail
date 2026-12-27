package com.otusfoss.mail.core.dates.domain

import kotlin.test.Test

/** What is off beside a visit leaves it: an extra, a neighbour's, another doctor's, the other guests. */
class OffBesideTest {
    @Test
    fun anExtraThatIsOffLeavesTheConfirmedVisit() =
        stands(
            "We've cancelled your earlier request for a cot, as you asked.",
            "Votre demande d'une chambre communicante est annulée.",
            "The parking space you wanted has been cancelled.",
            "Der Sonnenschirm in der ersten Reihe wurde storniert.",
            "La colazione sul terrazzo è stata annullata.",
            "Il prelievo del mattino è sospeso per tutti.",
        )

    @Test
    fun whatIsNamedAgainOrBesideTheBookingGoesWithIt() {
        goes("Your breakfast has been cancelled. The breakfast was all you had booked with us.")
        goes("Your booking and its breakfast have been cancelled.")
        goes("La prenotazione, colazione inclusa, è stata annullata.")
        goes("Your flight and breakfast have been cancelled.")
        stands("Breakfast on your flight has been cancelled.")
    }

    @Test
    fun aNeighboursVisitLeavesIt() =
        stands(
            "Der Besuch im Nachbarhaus wurde verschoben.",
            "The appointment next door has been cancelled.",
            "La visite de l'immeuble voisin est annulée.",
            "La visita nella casa accanto è stata rinviata.",
        )

    @Test
    fun anotherPractitionersDiaryLeavesIt() {
        stands(
            "Dr Ambler is on leave, so her appointments in March are cancelled.",
            "Frau Quist ist krank, ihre Termine werden abgesagt, seine Sprechstunden auch.",
            "Le Dr Valmont est en congé, ses rendez-vous sont annulés.",
            "La dottoressa Ferri è assente: i suoi appuntamenti sono rinviati.",
        )
        goes("Dr Ambler is on leave, so her appointments are cancelled, yours too.")
    }

    @Test
    fun thePractitionerOfTheVisitTakesItAlong() =
        check(
            mail(
                "Your visit",
                "You are booked with Dr Ambler on 12 March 2027 at 10:00.\n" +
                    "Dr Ambler is ill, so her appointments are cancelled.",
            ),
        )

    @Test
    fun othersWhoCannotComeLeaveIt() {
        visitStays(
            "Ria and Jonas have had to cancel, so we're six now.",
            "Ria und Jonas müssen absagen, wir sind also nur noch zu sechst.",
            "Ria et Jonas doivent annuler, on sera donc six.",
            "Ria e Jonas devono disdire, quindi siamo in sei.",
        )
        visitTakenBack("Ria and I have to cancel, so we're out.")
    }

    @Test
    fun anExtraGivenAsTheReasonTakesTheVisitAlong() {
        visitTakenBack(
            "Your concert has been cancelled because the support act is ill.",
            "Das Konzert wurde abgesagt, weil die Vorband krank ist.",
            "Das Konzert und das Vorprogramm wurden abgesagt.",
        )
        visitStays(
            "Due to illness the support act has been cancelled.",
            "Because the singer is ill, the support band has had to be cancelled.",
        )
    }

    @Test
    fun theRestThatStandsLeavesItBesideAnotherThing() {
        visitStays(
            "We have to cancel the hammock by the window. Everything else stays as booked.",
            "Die Sauna müssen wir leider streichen. Alles andere bleibt wie gebucht.",
            "Nous devons annuler le kayak. Le reste est maintenu.",
            "Dobbiamo annullare il gazebo. Tutto il resto rimane come prima.",
        )
        visitStays(
            "Unfortunately the kayak is gone, you will get 12 € back. Everything else stays as booked.",
        )
        visitTakenBack(
            "We have to cancel your lesson. All other lessons go ahead.",
            "Thursday is off. All other days go ahead.",
            "We have to cancel the class. All other classes go ahead.",
        )
    }

    private fun confirmed(
        beside: String,
        expected: String,
    ) = mail(
        "Your booking",
        "Your appointment is confirmed for Friday 12 March 2027 at 10:00.\n$beside",
        expected,
    )

    private fun stands(vararg beside: String) =
        check(*beside.map { confirmed(it, "Event 2027-03-12 10:00") }.toTypedArray())

    private fun goes(beside: String) = check(confirmed(beside, ""))
}
