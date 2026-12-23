package com.otusfoss.mail.core.dates.domain

import kotlin.test.Test

/** Visits that are somebody else's, over, or only shown as an example. */
class NotTheReadersVisitDatesTest {
    @Test
    fun whatAThirdPersonHasOrWasGivenIsNotTheReaders() =
        check(
            tuesday("she", "Sie hat den Termin für die Brille bekommen: Freitag, 22. Januar um 7 Uhr."),
            tuesday("got it", "Lorenz ha ottenuto un colloquio, confermato per venerdì 22 gennaio alle 14.30."),
            tuesday("given", "Mira has been offered an interview on Friday 22 January at 10am, you know."),
            tuesday(
                "polite you",
                "Sie haben einen Termin am Freitag, 22. Januar um 10 Uhr bekommen.",
                "Event 2027-01-22 10:00",
            ),
        )

    @Test
    fun aFinishedVisitIsNoneButABookingThatIsCompleteStands() =
        check(
            tuesday("done", "Ihr Servicetermin am Freitag, 22. Januar um 7:30 Uhr ist abgeschlossen."),
            tuesday("fatto", "Il suo intervento di venerdì 22 gennaio alle 8 è concluso."),
            tuesday(
                "made",
                "Your booking is complete: your appointment on Friday 22 January at 10am.",
                "Event 2027-01-22 10:00",
            ),
        )

    @Test
    fun anExampleIsNoDate() =
        check(
            tuesday("esempio", "Riceve un SMS, per esempio: \"Appuntamento confermato: ven 22 gennaio ore 7:40\"."),
            tuesday("example", "We text you, for example: your appointment is booked for 22 January at 10am."),
        )
}
