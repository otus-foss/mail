package com.otusfoss.mail.core.dates.domain

import kotlin.test.Test

private const val ROUTE = "Kelsworth|Lisbon|12 May 2027"

/** A table of trips: the leg out counts, with its hour, whatever total stands below. */
class TripTableDatesTest {
    @Test
    fun theLegOutCountsBesideItsReturn() =
        check(
            mail(
                "Your sailing is booked",
                "Outward: Rosscarrow to Cherville, Monday 2 August 2027, departs 09:00\n" +
                    "Return: Cherville to Rosscarrow, Monday 16 August 2027, departs 21:30\nTotal paid: £110.00",
                "Event 2027-08-02 09:00",
            ),
            mail(
                "Ta traversée",
                "Aller : Calvi vers Nice, samedi 13 février 2027, départ 10:20\n" +
                    "Retour : Nice vers Calvi, samedi 20 février 2027, départ 16:00",
                "Event 2027-02-13 10:20",
            ),
        )

    @Test
    fun aStationAndItsTimeAreRead() =
        check(
            mail(
                "Buchungsbestätigung Zürich - Lissabon",
                "Flug\tHA 2086\nDatum\tSamstag, 16. Oktober 2027\nAbflug\tZürich, 11:50\n" +
                    "Ankunft\tLissabon, 13:45\nTotal\tCHF 189.00",
                "Event 2027-10-16 11:50",
            ),
            mail(
                "Ihre Fahrkarte",
                "Hinfahrt\tMi, 22.12.2027\nAb\tFreiburg Hbf 15:36, Gleis 1\nAn\tBremen Hbf 21:49\nPreis\t45,90 €",
                "Event 2027-12-22 15:36",
            ),
            mail(
                "Ihre Buchung",
                "Datum: 20. März 2027\nAbfahrt: Luzern, 09:15\nAnkunft: Lugano, 11:20\nTotal: CHF 52.00",
                "Event 2027-03-20 09:15",
            ),
        )

    @Test
    fun aTableOfTrainsUnderItsTotalIsATrip() =
        check(
            mail(
                "Riepilogo viaggio Torino - Lecce",
                "Data\tTreno\tDa\tOre\tA\tOre\nven 25/06/2027\t9515\tTorino\t08:10\tBologna\t10:30\n" +
                    "Totale\t139,70 €",
                "Event 2027-06-25 08:10",
            ),
        )

    @Test
    fun aTableFromHereToThereIsNoTripWhenTheMailSpeaksOfNone() =
        check(
            mail("Cheap flights this spring", table("From|To|Date|Departs|Price", "$ROUTE|07:10|from £49")),
            mail("Colleagues' travel", table("Name|From|To|Date|Departs", "Tom Reed|$ROUTE|07:10")),
            mail("Scheduled deliveries", table("From|To|Date|Time", "Depot A|Shop 4|12 May 2027|07:10")),
            mail("Bus replacement", table("From|To|Date|Departs", "$ROUTE|07:10")),
            mail(
                "Your trip to Lisbon",
                table("From|To|Date|Departs|Price", "$ROUTE|07:10|£49"),
                "Event 2027-05-12 07:10",
            ),
        )

    @Test
    fun anAdvertAndGoodsAreNoTrip() =
        check(
            mail(
                "Offer",
                "Ferry deals from £19. Book now.\nOutward: Ellen to Craig, Saturday 20 February 2027, departs 08:20",
            ),
            mail("Freight notice", "Date: 1 April 2027\nDeparture: Rotterdam, 11:50\nTotal: €900"),
            mail("Neue Preise", "Ab: 1. März 2027\nPreis: CHF 49.00"),
        )
}
