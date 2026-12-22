package com.otusfoss.mail.core.dates.domain

import kotlin.test.Test

/** Forms that a first run over new mails did not find. */
class MissedFormDatesTest {
    @Test
    fun aStaysEndColumnAndTwoColumnRows() =
        check(
            tuesday("stay", "Anreise Abreise Zimmer\n12.03.2027 14.03.2027 Doppelzimmer", "Event 2027-03-12"),
            tuesday("trial", "Testphase endet 21.01.2027\nDanach CHF 6.00 pro Monat", "TrialEnd 2027-01-21"),
            tuesday("deadline", "What Deadline\nOnline tax return 31 January 2027", "Due 2027-01-31"),
            tuesday(
                "the heading names the bill",
                "Avviso Importo Scadenza\nTassa rifiuti 64,00 € 16/02/2027",
                "Due 2027-02-16",
            ),
            tuesday(
                "one row of a booking",
                "Your ferry booking\nOutbound Fri 5 March 2027 08:15 Portsmouth to Caen",
                "Event 2027-03-05 08:15",
            ),
            tuesday(
                "a heading names the table",
                "Your table is confirmed\nDate Saturday 13 February 2027\nTime 19:30",
                "Event 2027-02-13 19:30",
                subject = "All yours",
            ),
        )

    @Test
    fun renewalsAndBookingsInOtherWords() =
        check(
            tuesday("rolls over", "Your Fibre 500 plan rolls over on 6 February 2027.", "Renewal 2027-02-06"),
            tuesday(
                "reconduit",
                "Votre abonnement sera reconduit automatiquement le 1er février 2027.",
                "Renewal 2027-02-01",
            ),
            tuesday(
                "verb last",
                "Du bist am Dienstag, 9. Februar 2027 um 17:15 Uhr eingetragen.",
                "Event 2027-02-09 17:15",
            ),
            tuesday(
                "examination",
                "This is to remind you that your eye examination is on Friday 22 January 2027 at 14:45.",
                "Event 2027-01-22 14:45",
            ),
            tuesday(
                "plaisir de vous convier",
                "Nous avons le plaisir de vous convier à un entretien le mardi 26 janvier 2027 à 9h00.",
                "Event 2027-01-26 09:00",
            ),
            tuesday(
                "library rows",
                "You have 2 items on loan.\nThe Salt Path due 19 January 2027\nNight Trains due 26 January 2027",
                "Due 2027-01-19",
            ),
        )

    @Test
    fun moreHeadingsClockWordsAndVisitNouns() =
        check(
            tuesday(
                "Ankunft",
                "Flug Abflug Ankunft\nLX 1020 06.02.2027 10:15 06.02.2027 11:45",
                "Event 2027-02-06 10:15",
            ),
            tuesday("Anmeldeschluss", "Lager Anmeldeschluss\nSommerlager Jura 31.01.2027", "Due 2027-01-31"),
            tuesday(
                "by noon",
                "Your essay must be submitted by 12 noon on Monday 25 January 2027.",
                "Due 2027-01-25",
            ),
            tuesday("should reach us", "Your instalment should reach us by 15 February 2027.", "Due 2027-02-15"),
            tuesday(
                "Hoi",
                "Hoi Nina, dein Termin am Donnerstag, 28. Januar 2027 um 16:30 Uhr ist reserviert.",
                "Event 2027-01-28 16:30",
            ),
            tuesday(
                "Besichtigung",
                "Gerne bestätige ich Ihnen die Besichtigung am Samstag, 23. Januar 2027 um 11:00 Uhr.",
                "Event 2027-01-23 11:00",
            ),
            tuesday(
                "an appointment row with a time row",
                "Appointment Tuesday 2 February 2027\nTime 11:00\nVet Dr Amoah",
                "Event 2027-02-02 11:00",
                subject = "Booking for Pickle",
            ),
        )

    @Test
    fun whatMerelyLooksLikeOneOfTheseGivesNothing() =
        check(
            tuesday("a colleague leaves", "Departing Friday 5 March 2027 17:00, Sam will be leaving the team."),
            tuesday("a baby in a library's mail", "The baby is due 3 February 2027. Your library sends its love."),
        )
}
