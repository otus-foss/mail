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
}
