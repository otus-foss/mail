package com.otusfoss.mail.core.dates.domain

import kotlin.test.Test

/** A rule for every visit and a condition with no "if" are no news about this one. */
class NoNewsTest {
    @Test
    fun aRuleForAnyOfThemLeavesTheVisit() =
        visitStays(
            "Passé ce délai, tout rendez-vous annulé ou non honoré est dû.",
            "Chaque séance annulée le jour même reste due.",
            "Any table not claimed within ten minutes is released.",
            "Every lesson cancelled late is charged in full.",
            "Jeder kurzfristig abgesagte Termin wird verrechnet.",
            "Ogni visita disdetta in ritardo viene addebitata.",
        )

    @Test
    fun theFeeForSuchOnesIsARuleWithNoWordForEveryOne() {
        visitStays(
            "Missed or cancelled appointments are charged at £20.",
            "Cancelled tables are charged £10 per head.",
            "Please note: cancelled bookings incur a fee of £10.",
            "Les rendez-vous annulés ou manqués sont facturés 20 €.",
        )
        visitTakenBack("The cancelled appointments are charged at £20.")
    }

    @Test
    fun aGermanSentenceThatOpensWithItsVerbIsACondition() =
        visitStays(
            "Wird das Zimmer anderweitig vergeben, entfällt die Gebühr.",
            "Kann der Platz neu vergeben werden, entfällt die Stornogebühr.",
            "Werden die Karten nicht bis Freitag abgeholt, werden sie storniert.",
            "Fällt die Führung aus, erhalten Sie Ihr Geld zurück.",
            "Fällt der Ausflug wegen Schnee aus, entstehen Ihnen keine Kosten.",
            "Fällt die Fahrt aus, fallen keine Gebühren an.",
        )

    @Test
    fun whatHappenedOrNamesADayIsNews() =
        visitTakenBack(
            "Every class on Thursday is cancelled because of the heating.",
            "Each of your appointments with us has been cancelled.",
            "Jeder Termin am Donnerstag wurde abgesagt.",
            "Unfortunately every lesson is cancelled.",
            "Wird leider nichts, Ihr Termin wurde gestrichen.",
            "Ogni lezione di giovedì è annullata.",
            "Toute la séance est annulée.",
            "Any appointment you have with us is cancelled.",
            "Every lesson this week is off.",
        )

    @Test
    fun aRuleMayFollowAWordThatAnnouncesIt() =
        visitStays(
            "Rappel : tout rendez-vous annulé le jour même est dû.",
            "Please note: every lesson cancelled late is charged in full.",
            "Zur Erinnerung: Jeder kurzfristig abgesagte Termin wird verrechnet.",
        )

    @Test
    fun whatIsSaidOfEveryLessonAfterTheNewsLeavesTheNews() =
        visitTakenBack(
            "Your appointment is cancelled and we will refund every lesson you have paid for.",
            "Le rendez-vous est annulé, toute séance déjà payée sera remboursée.",
            "Due to a burst pipe every appointment is cancelled until we reopen.",
        )
}
