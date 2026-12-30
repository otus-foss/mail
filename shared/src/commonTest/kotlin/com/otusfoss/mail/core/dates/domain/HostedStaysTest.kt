package com.otusfoss.mail.core.dates.domain

import kotlin.test.Test

/** A host who expects or has the reader, and other words for a stay from day to day. */
class HostedStaysTest {
    @Test
    fun aHostSaysFromWhichDayTheyHaveTheReader() =
        check(
            mail("Re: room", "We have you with us from Friday 7 May to Sunday 9 May 2027.", "Event 2027-05-07"),
            mail("Re: Zimmer", "Wir erwarten Sie vom 12. bis 14. Februar 2027.", "Event 2027-02-12"),
            mail("Re: chambre", "Nous vous attendons du 19 au 22 mars 2027.", "Event 2027-03-19"),
            mail("Re: camera", "Vi aspettiamo dal 4 all'11 luglio 2027.", "Event 2027-07-04"),
            mail(
                "Re: Doppelzimmer",
                "Sie kommen am Freitag, 8. Oktober 2027 und bleiben bis Montag, 11. Oktober 2027.",
                "Event 2027-10-08",
            ),
        )

    @Test
    fun aLodgingSaidToBeHeldStartsOnItsFirstDay() =
        check(
            mail("Pine Lodge", "Your cabin is booked from 16 April through 19 April 2027.", "Event 2027-04-16"),
            mail("Chalet", "Gerne bestätige ich Ihnen das Chalet vom 17. bis 24. Juli 2027.", "Event 2027-07-17"),
            mail("Camping", table("Réservation confirmée", "Séjour|du 2 au 13 août 2027"), "Event 2027-08-02"),
        )

    @Test
    fun aFairAClosureAndSomebodyElsesStayAreNone() =
        check(
            mail("Fair", "We expect you at our stand from 7 to 9 May 2027."),
            mail("Fiera", "Vi aspettiamo alla fiera dal 1 all'8 giugno."),
            mail("Pool", "Your room is booked, and the pool is closed from 2 to 9 May."),
            mail("Update", "Paul's stay is confirmed from 14 to 17 January 2027."),
        )
}
