package com.otusfoss.mail.core.dates.domain

import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals

/** "This evening is off" after a day takes back that day of a series, and leaves the rest. */
class OneSessionTest {
    private fun daysOff(text: String): List<LocalDate?> =
        withdrawals("Your course", listOf(text), LocalDate(2027, 1, 12)).map { it.day }

    @Test
    fun theSessionPointedAtIsTheOnlyOneTakenBack() =
        listOf(
            "Am 23. Februar brauchen wir den Saal selber. Dieser Kursabend fällt aus.",
            "The hall is taken on 23 February. This session is cancelled.",
            "The boiler is replaced on 23 February. That evening is cancelled.",
            "Le 23 février, la mairie occupe la salle. Cette séance est annulée.",
            "Il 23 febbraio la palestra è occupata. Questa lezione è annullata.",
            "Am 23. Februar ist Elternabend. Diese Stunde fällt aus. Alle anderen Abende finden statt.",
        ).forEach { assertEquals(listOf<LocalDate?>(LocalDate(2027, 2, 23)), daysOff(it), it) }

    @Test
    fun aCourseOrAVisitIsNoSingleSession() =
        listOf(
            "Am 23. Februar wird der Saal gebraucht. Dieser Kurs fällt aus.",
            "We were to start on 23 February. This course is cancelled.",
            "Am 23. Februar wird der Raum gebraucht. Dieser Termin fällt aus.",
            "You wrote to us on 23 February. This session is cancelled.",
        ).forEach { assertContains(daysOff(it), null, it) }

    @Test
    fun theMailThatListsTheSessionsKeepsItsFirst() =
        check(
            mail(
                "Your course",
                "Your lesson is confirmed for Friday 12 March 2027 at 18:00.\n" +
                    "The hall is taken on 19 March. This lesson is cancelled.",
                "Event 2027-03-12 18:00",
            ),
        )

    @Test
    fun theDayTheSenderIsBackIsNotTheSessions() =
        listOf(
            "Ich bin bis zum 23. Februar krankgeschrieben. Diese Stunde fällt aus.",
            "I'm back on 23 February. This lesson is cancelled.",
        ).forEach { assertContains(daysOff(it), null, it) }

    @Test
    fun theSameSentenceUnderTwoDaysTakesBoth() =
        check(
            mail(
                "Your course",
                "Your lesson is confirmed for Friday 12 March 2027 at 18:00.\n" +
                    "The hall is taken on 5 March 2027.\nThis lesson is cancelled.\n" +
                    "The hall is taken on 12 March 2027.\nThis lesson is cancelled.",
            ),
        )
}
