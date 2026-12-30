package com.otusfoss.mail.core.dates.domain

import kotlin.test.Test

/** A list of days, and a table with a row for each session, start on the first still to come. */
class ListedDaysTest {
    @Test
    fun aListOfSessionsStartsOnItsFirstDay() =
        check(
            mail("Inscription confirmée", "Nous nous retrouverons les mercredis 5, 12 et 19 mai.", "Event 2027-05-05"),
            mail("You're enrolled", "Your classes are on February 4, 11 and 18, 2027.", "Event 2027-02-04"),
            mail(
                "Anmeldung bestätigt",
                "Die Kursabende sind der 7., der 14. und der 21. September 2027.",
                "Event 2027-09-07",
            ),
            mail(
                "Iscrizione confermata",
                "La sua iscrizione al corso è confermata: 10, 17 e 24 maggio.",
                "Event 2027-05-10",
            ),
        )

    @Test
    fun openingDaysAndAChoiceAreNoSeries() =
        check(
            mail("Booking confirmed", "The pool is closed on 5, 12 and 19 May 2027."),
            mail("Buchung bestätigt", "Zur Wahl stehen die Kurstage am 5., 12. und 19. Mai."),
            mail("Booking confirmed", "Choose your class: 5, 12 or 19 May 2027."),
            mail("Iscrizione confermata", "La segreteria è chiusa il 2, 9 e 16 aprile."),
        )

    @Test
    fun aRoomNumberAndAStretchAreNoList() =
        check(
            mail("Booking confirmed", "Your class is in room 5, 12 May 2027 at 10:00.", "Event 2027-05-12 10:00"),
            mail("Booking confirmed", "Your class runs between 5 and 12 May 2027.", ""),
        )

    @Test
    fun aRowForEachSessionStartsOnTheFirst() {
        val rows = table("Séance|Date|Salle", "Séance 1|16.02.2027|Salle A", "Séance 2|23.02.2027|Salle A")
        check(mail("Inscription confirmée", rows, "Event 2027-02-16"))
    }
}
