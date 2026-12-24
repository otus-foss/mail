package com.otusfoss.mail.core.dates.domain

import kotlin.test.Test

private const val TEN = "Event 2027-01-19 10:00"

/** A visit said without a word for one: put down, dropping by, coming over or starting a course. */
class OtherWordedVisitDatesTest {
    @Test
    fun putDownComingByAndTheFirstLessonAreVisits() =
        check(
            tuesday("eingetragen", "Ich habe Sie am Dienstag, 19. Januar um 10 Uhr für die Wartung eingetragen.", TEN),
            tuesday("got you", "We've got you down for Tuesday 19 January at 10am for the boiler.", TEN),
            tuesday("passe", "Je passe poser les rideaux mardi 19 janvier à 10h.", TEN),
            tuesday("passeremo", "Passeremo a ripararla martedì 19 gennaio alle 10:00.", TEN),
            tuesday("to us", "You're coming to us on Tuesday 19 January at 10am.", TEN),
            tuesday("Stunde", "Unsere erste Stunde ist am Dienstag, 19. Januar um 10 Uhr.", TEN),
            tuesday("CET", "Our first lesson is on Tuesday 19 January at 10:00 CET.", "Event 2027-01-19"),
            tuesday(
                "Also",
                "Wie ausgemacht habe ich Ihnen 10 Uhr eingetragen.\n\n" +
                    "Also: Dienstag, 19. Januar, 10 Uhr, zwei Personen. Das ist fest reserviert.",
                TEN,
                subject = "Ihr Tisch bei uns",
            ),
        )

    @Test
    fun offersQuestionsAndOtherPeoplesVisitsAreNone() =
        check(
            tuesday("soll ich", "Soll ich Sie am Dienstag, 19. Januar um 10 Uhr eintragen?"),
            tuesday("can", "We can get you down for Tuesday 19 January at 10am if you like."),
            tuesday("could", "Je pourrais passer poser les rideaux mardi 19 janvier à 10h ?"),
            tuesday("if", "Se vuole, passiamo a ripararla martedì 19 gennaio alle 10:00."),
            tuesday("free", "Venez nous voir mardi 19 janvier à 10h, entrée libre."),
            tuesday("Tom", "Tom is coming to us on Tuesday 19 January at 10am, so we'll be busy."),
            tuesday("percent", "Our first lesson is on Tuesday 19 January at six percent off."),
        )
}
