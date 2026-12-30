package com.otusfoss.mail.core.dates.domain

import kotlin.test.Test

/** The rows and labels a booking or a change of a trip writes its day and time in. */
class TripRowDatesTest {
    private val out = "Event 2027-04-03 11:25"

    @Test
    fun aLineRuledUnderTheHeadingsEndsNoTable() =
        check(
            mail(
                "Deine Fahrkarte",
                "Halt  Datum  Zeit  Gleis\n------------------\nAadorf  03.04.2027  ab 11:25  2",
                out,
            ),
        )

    @Test
    fun aFirstRowThatABreakCutsShortIsRead() =
        check(
            mail(
                "Your flight",
                table("Date|From|To|Flight", "Sat 3 April 2027|11:25<br>Aadorf|13:10<br>Buchs|AX 418"),
                out,
            ),
        )

    @Test
    fun aWayBackFurtherDownWithItsDayShowsATrip() {
        val body =
            "ALLER samedi 3 avril 2027\n11h25 Aadorf\nTrain 41\n" +
                "Voiture 8\nPlace 72\n14h31 Buchs\nRETOUR lundi 5 avril 2027"
        check(mail("Votre commande", body, out))
    }

    @Test
    fun aTimetablesFirstDepartureGivesTheTimeOfTheDayOfTravel() =
        check(
            mail(
                "Your booking",
                "Date of travel  Sat 3 Apr 2027\n  Dep  From  Arr  To\n  11:25  Aadorf  13:10  Buchs",
                out,
            ),
            mail(
                "Riepilogo viaggio",
                "Data  sabato 3 aprile 2027\nPartenza  Stazione  Arrivo  Stazione\n11:25  Aadorf  13:10  Buchs",
                out,
            ),
        )

    @Test
    fun aFlightsNumberAndPlaceMayStandBeforeItsTime() =
        check(
            mail("Your booking", table("Outbound|Sat 3 April 2027, AX 418, Aadorf 11:25 to Buchs 13:10"), out),
            mail("Cheap flights", table("Deal|Sat 3 April 2027, AX 418, Aadorf 11:25 to Buchs from £19")),
        )

    @Test
    fun aNewDepartureNeedsItsTime() =
        check(
            mail("Your train", table("Your new train|Saturday 3 April 2027, 11:25 from Aadorf"), out),
            mail("Votre vol", table("Date|samedi 3 avril 2027", "Nouvelle heure de départ|11h25"), out),
            mail("Dein Flug", table("Datum|Samstag, 3. April 2027", "Neue Abflugzeit|11:25 (bisher 12:10)"), out),
            mail("Team news", table("New departure|3 April 2027, our colleague Ana moves on")),
            mail("Route launch", table("New flight|3 April 2027, 06:00 daily to Buchs")),
        )

    @Test
    fun ofBeforeAndNowOnlyNowSpeaks() =
        check(
            mail(
                "Your flight has changed",
                table(
                    "|Before|Now",
                    "Date|Sat 3 April 2027|Sat 3 April 2027",
                    "Departs Aadorf|10:10|11:25",
                ),
                out,
            ),
            mail("Prices", table("|Before|Now", "Monthly fee|CHF 12.00|CHF 14.00", "From|1 March 2027|1 April 2027")),
        )
}
