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
}
