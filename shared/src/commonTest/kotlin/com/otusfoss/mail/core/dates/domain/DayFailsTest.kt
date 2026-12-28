package com.otusfoss.mail.core.dates.domain

import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals

/** A later mail that says no to a day, or that the sender's place is closed then. */
class DayFailsTest {
    @Test
    fun aNoToADayTakesTheVisitBack() =
        visitTakenBack(
            "Thursday isn't going to work after all.",
            "I'm afraid I can't make the 28th any more.",
            "Donnerstag klappt bei mir doch nicht.",
            "Am 28. geht es leider nicht.",
            "Jeudi, ce ne sera finalement pas possible.",
            "Giovedì purtroppo non riesco.",
        )

    @Test
    fun noLessonOnTheDayTakesTheVisitBack() =
        visitTakenBack(
            "No lesson on Thursday, I'm afraid.",
            "Kein Unterricht am Donnerstag, ich bin krank.",
            "Pas de cours demain.",
            "Niente lezione giovedì, ho la febbre.",
        )

    @Test
    fun noOtherVisitOnTheDayLeavesTheReaders() =
        visitStays(
            "We have no earlier appointment on Thursday, so it stays at 10.",
            "There is no second lesson on Thursday.",
            "Je n'ai plus de rendez-vous jeudi.",
        )

    @Test
    fun noTroubleOnTheDayLeavesIt() =
        visitStays(
            "There's no lift on Thursday, so please take the stairs.",
            "Kein Problem am Donnerstag, wir bringen alles mit.",
            "Pas de souci pour jeudi, tout est prêt.",
            "Niente paura, giovedì portiamo tutto noi.",
        )

    @Test
    fun aNoToSomethingElseOnThatDayLeavesIt() =
        visitStays(
            "The lift doesn't work on Thursday, please take the stairs.",
            "I won't have the report ready before Thursday.",
            "Am Donnerstag bitte nicht vor der Einfahrt parkieren.",
            "If Thursday doesn't work, let me know.",
            "Isn't Thursday a holiday?",
        )

    @Test
    fun aClosedPlaceTakesOnlyThatDaysVisit() =
        assertEquals(listOf(28), daysTakenBack("Our practice is closed on 28 January."))

    @Test
    fun eachDayOfAListIsTakenBack() {
        assertEquals(listOf(21, 28), daysTakenBack("Our practice is closed on 21 and 28 January."))
        assertEquals(listOf(14, 21, 28), daysTakenBack("Die Kursabende am 14., 21. und 28. Januar fallen aus."))
        assertEquals(listOf(21), daysTakenBack("Les cours des 7 et 21 janvier sont annulés."))
    }

    @Test
    fun aPlaceClosedOnAWeekdayOrForNowTakesTheVisitBack() =
        visitTakenBack(
            "Because of the storm we will close on Thursday.",
            "The studio is closed until further notice.",
            "Die Praxis bleibt bis auf Weiteres geschlossen.",
        )

    @Test
    fun aClosedGateAClosedAfternoonAndARuleLeaveIt() =
        visitStays(
            "The car park is closed on Thursday.",
            "We are closed on Thursday afternoon.",
            "The west gate is closed at the moment.",
        )

    @Test
    fun aSignUpThatClosesLeavesTheVisit() =
        visitStays(
            "Registration is closed on 28 January 2027.",
            "Registration will close on 28 January 2027.",
            "Die Anmeldung ist am 28. Januar 2027 geschlossen.",
        )

    @Test
    fun aLongReasonKeepsTheCancellationToItsDay() =
        assertEquals(
            listOf(29),
            daysTakenBack(
                "Your appointment on 29 January 2027 is cancelled because " +
                    "the venue requires urgent repairs and ".repeat(12) + "we cannot host you.",
            ),
        )

    private fun daysTakenBack(text: String): List<Int?> =
        withdrawals("Hello", listOf(text), LocalDate(2027, 1, 12)).map { it.day?.day }
}
