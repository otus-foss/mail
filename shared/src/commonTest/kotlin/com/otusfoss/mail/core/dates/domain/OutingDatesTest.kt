package com.otusfoss.mail.core.dates.domain

import kotlin.test.Test

private const val AT_QUARTER_PAST = "Event 2027-01-22 08:15"

/** Outings of a class or a club: a day for a reader who is told where to be or what to bring. */
class OutingDatesTest {
    @Test
    fun anOutingThatPreparesItsReaderIsADate() =
        check(
            tuesday(
                "Klasse",
                "Die Klasse 2a fährt am Freitag, 22. Januar nach Winterthur.\n" +
                    "Besammlung ist um 8.15 Uhr beim Schulhaus. Bitte Znüni mitgeben.",
                AT_QUARTER_PAST,
            ),
            tuesday(
                "classe",
                "La classe de Mme Roux part au musée le vendredi 22 janvier.\n" +
                    "Rendez-vous à 8h15 devant l'école. Merci de prévoir un pique-nique.",
                AT_QUARTER_PAST,
            ),
            tuesday(
                "gita",
                "La classe 3B va al museo venerdì 22 gennaio.\n" +
                    "Ritrovo alle 8:15 davanti alla scuola, portare il pranzo al sacco.",
                AT_QUARTER_PAST,
            ),
            tuesday(
                "Year 3",
                "Year 3 goes to the farm on Friday 22 January.\nPlease be at school by 8.15 with a packed lunch.",
                AT_QUARTER_PAST,
            ),
            tuesday(
                "Gruppe",
                "Unsere Gruppe fährt am Samstag, 23. Januar nach Uster.\nTreffpunkt 9 Uhr, Hallenschuhe mitnehmen.",
                "Event 2027-01-23 09:00",
            ),
        )

    @Test
    fun theHourOfComingBackIsNoStart() =
        check(
            tuesday(
                "museum",
                "Year 4 visits the museum on Friday 22 January and returns at 15:30.\n" +
                    "Meet at the school gate at 8:15. Please bring a packed lunch.",
                AT_QUARTER_PAST,
            ),
            tuesday(
                "return only",
                "Year 3 goes to the farm on Friday 22 January, back at 16:00. Please bring a packed lunch.",
                "Event 2027-01-22",
            ),
            tuesday(
                "zurück",
                "Die Klasse 4b geht am Freitag, 22. Januar ins Museum und ist um 16 Uhr zurück.\n" +
                    "Bitte ein Znüni mitnehmen.",
                "Event 2027-01-22",
            ),
            tuesday(
                "two hours",
                "The Year 3 trip is on Friday 22 January at 14:00.\nThe Year 3 trip is on Friday 22 January " +
                    "at 16:00.\nPlease bring a packed lunch.",
                "Event 2027-01-22",
            ),
        )

    @Test
    fun newsAdvertsAndOutingsInDoubtAreNone() =
        check(
            tuesday("paper", "Die Klasse 4b fährt am Freitag, 22. Januar nach Bern, berichtet die Zeitung."),
            tuesday("off", "The Year 3 trip on Friday 22 January is cancelled. Please bring a packed lunch as usual."),
            tuesday("open", "Ob die Klasse 2a am Freitag, 22. Januar fährt, ist noch offen. Bitte Znüni mitgeben."),
            tuesday("friends", "We're going to Rome on Friday 22 January! Don't forget to bring a friend."),
            tuesday("minutes", "Der Verein fährt am Samstag, 23. Januar ins Lager. Traktanden siehe unten."),
        )
}
