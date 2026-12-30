package com.otusfoss.mail.core.dates.domain

import kotlin.test.Test

/** Times that stand apart from their day or are said without a word for a time. */
class TimeBesideDayDatesTest {
    @Test
    fun aTimeLabelledRightUnderADayIsItsTime() =
        check(
            mail("Vos places", "Merci.\nDate\ndimanche 5 décembre 2027\nHeure\n15h00", "Event 2027-12-05 15:00"),
            mail(
                "Vos places",
                "Merci.\nDate\ndimanche 5 décembre 2027\nGuichet\ndès 14h00",
                "Event 2027-12-05",
            ),
        )

    @Test
    fun theShowStartsAfterTheDoors() =
        check(
            mail("Your tickets", table("Date|Friday 29 October 2027", "Doors|7pm, show 8pm"), "Event 2027-10-29 20:00"),
        )

    @Test
    fun italianSaysAnHourWithAlleAlone() =
        check(
            mail("Pranzo", "Ti aspettiamo sabato 20 novembre alle 13 alla Trattoria.", "Event 2027-11-20 13:00"),
            mail(
                "Termin",
                "Ihr Termin ist am Samstag, 20. November 2027. Wir begrüssen alle 13 Teilnehmenden.",
                "Event 2027-11-20",
            ),
        )

    @Test
    fun partsOfAnHourAreMinutes() =
        check(
            mail("Visita", "La aspettiamo sabato 20 novembre alle 8 e mezza.", "Event 2027-11-20 08:30"),
            mail("Visita", "La aspettiamo sabato 20 novembre alle 9 e un quarto.", "Event 2027-11-20 09:15"),
            mail("Visite", "Nous vous attendons le samedi 20 novembre à 18h et demie.", "Event 2027-11-20 18:30"),
            mail("Visite", "Nous vous attendons le samedi 20 novembre à 14 heures et demie.", "Event 2027-11-20 14:30"),
            mail("Visite", "Nous vous attendons le samedi 20 novembre dès 15h.", "Event 2027-11-20 15:00"),
        )

    @Test
    fun insteadOfAVisitThatIsOffTheSenderComesOnTheDayBelow() =
        check(
            mail(
                "Terminverschiebung",
                "Den Termin müssen wir absagen. Dafür kommen wir in der Woche darauf:\n" +
                    "Donnerstag, 24. Juni 2027, 08.20 Uhr",
                "Event 2027-06-24 08:20",
            ),
            mail("Newsletter", "Dafür kommen wir alle zusammen:\nSamstag, 3. Juli 2027"),
            mail("Absage", "Den Termin sagen wir ab. Dafür kommen wir nicht mehr:\nSamstag, 3. Juli 2027"),
        )

    /** The reader's own hour would be a guess. */
    @Test
    fun anHourOfAnotherTimeZoneLeavesTheDayAlone() =
        check(
            mail("an offset", "Appointment: 29 January 2027 at 14:00 +05:30", "Event 2027-01-29"),
            mail("without a colon", "Appointment: 29 January 2027 at 14:00 -0500", "Event 2027-01-29"),
            mail("a named zone", "Appointment: 29 January 2027 at 14:00 (AEDT)", "Event 2027-01-29"),
            mail("a guest", "Appointment: 29 January 2027 at 14:00 +1 guest", "Event 2027-01-29 14:00"),
            mail("an end", "Appointment: 29 January 2027 at 14:00-15:30", "Event 2027-01-29 14:00 90m"),
        )
}
