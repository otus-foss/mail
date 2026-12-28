package com.otusfoss.mail.core.dates.domain

import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals

/** A mail that moves a visit and names one new day gives that day as its own. */
class NewDayTest {
    @Test
    fun aNewStartALabelAndAMovedShowGiveTheNewDay() {
        gives("2027-02-05 18:00", "Neuer Beginn: Freitag, 5. Februar 2027, 18:00 Uhr")
        gives("2027-02-05 14:00", "New visit: Friday 5 February, 2pm")
        gives("2027-02-05 20:00", "Le concert est reporté au vendredi 5 février à 20h.")
        gives("2027-02-05 21:00", "Il concerto è stato rinviato a venerdì 5 febbraio alle 21.")
        gives("2027-02-05 17:00", "L'ho spostata a venerdì 5 febbraio alle 17.")
    }

    @Test
    fun aDayAgreedOnInsteadIsGiven() {
        gives("2027-02-05 11:00", "That works for me. So it's Friday 5 February at 11:00.")
        gives("2027-02-05 10:15", "Das passt mir gut. Dann also neu Freitag, 5. Februar um 10.15 Uhr.")
        gives("2027-02-05 10:15", "Parfait, ce sera donc le vendredi 5 février à 10h15.")
        gives(
            "2027-02-07 12:30",
            "J'ai libéré la table de samedi et je vous ai mis dimanche 7 février à 12h30 à la place.",
        )
    }

    @Test
    fun anOfferAMaybeACallOffAndASignInGiveNone() {
        gives(null, "Dr Lee can see you on Friday 5 February at 2pm instead.")
        gives(null, "Le concert pourrait être reporté au vendredi 5 février.")
        gives(null, "Your flight on 5 February is now cancelled. We're sorry.")
        gives(null, "Neue Anmeldung am 05.02.2027 um 06:52.")
    }

    @Test
    fun aChangeToAnAccountGivesNoDay() {
        gives(
            null,
            "We have made a change to your privacy settings. This change takes effect on 29 January 2027 at 10:00.",
        )
        gives(null, "We have made a change to your password. You signed in on 4 January 2027 at 10:00.")
    }

    private fun gives(
        expected: String?,
        text: String,
    ) {
        val found = findWrittenDates(DateMail("Hello", listOf(text), LocalDate(2027, 1, 12)))

        assertEquals(expected, found.singleOrNull()?.let { "${it.day} ${it.time}" }, text)
    }
}
