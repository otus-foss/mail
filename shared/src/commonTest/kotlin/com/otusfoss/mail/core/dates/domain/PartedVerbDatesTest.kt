package com.otusfoss.mail.core.dates.domain

import kotlin.test.Test

/** "Fällt … aus", "sagen … ab", "call … off": the whole date may stand between the two parts. */
class PartedVerbDatesTest {
    @Test
    fun aDateBetweenThePartsStillTakesTheVisitBack() =
        visitTakenBack(
            "Leider fällt Ihr Termin am 28. Januar aus.",
            "Leider fällt Ihr Termin am Donnerstag, 28. Januar 2027 um 10.30 Uhr aus.",
            "Wegen Krankheit fällt der Kurs am 28.01.2027 aus.",
            "Leider findet Ihr Termin am Donnerstag, 28. Januar 2027 um 10 Uhr nicht statt.",
            "Leider kann Ihr Termin am Donnerstag, 28. Januar 2027 um 10 Uhr nicht stattfinden.",
            "Leider muss die Stunde am 28. Januar ausfallen.",
            "Wir sagen den Termin am 28.1. ab.",
            "We have to call your appointment on Thursday 28 January at 10.00 off.",
            "Purtroppo salta il suo appuntamento di giovedì 28 gennaio alle 10.",
        )

    @Test
    fun theDayThatIsOffIsNotShown() =
        check(
            tuesday("fällt aus", "Leider fällt Ihr Termin am Donnerstag, 28. Januar 2027 um 10 Uhr aus."),
            tuesday("sagen ab", "Leider sagen wir Ihren Termin am Donnerstag, 28. Januar 2027 um 10 Uhr ab."),
            tuesday("call off", "We have to call your appointment on Thursday 28 January at 10.00 off."),
            tuesday("salta", "Purtroppo salta il suo appuntamento di giovedì 28 gennaio alle 10."),
        )

    @Test
    fun aLiftOrTrainsThatFailLeaveTheVisit() =
        visitStays(
            "Am 28. Januar fällt der Lift aus, bitte nehmen Sie die Treppe.",
            "Im Haus fällt am 28. Januar der Strom aus, bringen Sie bitte eine Lampe mit.",
            "Am 28. Januar fallen wegen des Streiks viele Züge aus.",
        )

    @Test
    fun theSamePartsInAnotherMeaningLeaveIt() {
        visitStays(
            "Die Prüfung am 28. Januar fällt sicher gut aus, viel Glück!",
            "Wir sagen Ihnen am 28. Januar, ab wann der Lift wieder fährt.",
            "Die Stunde muss nicht ausfallen, wir haben eine Vertretung.",
            "We'll call you on 28 January once we set off.",
        )
        check(
            tuesday(
                "a discount",
                "Your appointment is confirmed for Thursday 28 January at 10 am. " +
                    "Call us on 020 7946 0000, the first visit is 20% off.",
                "Event 2027-01-28 10:00",
            ),
            tuesday(
                "the reader's to do",
                "Ihr Termin am Donnerstag, 28. Januar um 10 Uhr ist bestätigt. " +
                    "Sagen Sie den Termin bitte rechtzeitig ab.",
                "Event 2027-01-28 10:00",
            ),
        )
    }

    @Test
    fun aTrialEndsWithTheLastWordOfItsSentence() =
        check(
            mail("Deine Testphase", "Deine Testphase läuft am 29.01.2027 ab.", "TrialEnd 2027-01-29"),
            mail("Deine Testphase", "Deine Testphase für Planwise läuft am 29.01.2027 ab.", "TrialEnd 2027-01-29"),
            mail("Deine Testphase", "Deine Testphase läuft am 29.01.2027 an."),
            mail("Deine Testphase", "Deine Testphase für Planwise läuft am 29.01.2027 weiter."),
        )
}
