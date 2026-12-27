package com.otusfoss.mail.core.dates.domain

import kotlin.test.Test

/** A table's row of headings over its rows, as the text of a mail holds it. */
class TableRowDatesTest {
    @Test
    fun aDateIsReadUnderTheHeadingOfItsColumn() =
        check(
            tuesday(
                "renewal table",
                "Product Renewal date Price\nWeb Hosting Plus (12 months) 28 January 2027 € 95.88",
                "Renewal 2027-01-28",
            ),
            tuesday(
                "German renewal table",
                "Dienst Verlängerung am Laufzeit Betrag\nWebhosting Basic 08.02.2027 1 Jahr CHF 118.80",
                "Renewal 2027-02-08",
            ),
            tuesday(
                "bill table",
                "Amount due Due date\n$79.99 Jan 30, 2027",
                "Due 2027-01-30",
                subject = "Your bill is ready",
            ),
            tuesday(
                "stay table",
                "Check-in Checkout\nFriday, Mar 26, 2027 Monday, Mar 29, 2027\n3:00 PM 11:00 AM",
                "Event 2027-03-26",
            ),
            tuesday(
                "flight table",
                "Date Départ Arrivée Vol\nsamedi 27 février 2027 11:25 Genève (GVA) 12:50 Porto (OPO) NV 220",
                "Event 2027-02-27 11:25",
            ),
            tuesday(
                "two dates, two headings",
                "Invoice date Due date\n4 January 2027 3 February 2027",
                "Due 2027-02-03",
            ),
        )

    @Test
    fun ofSeveralRowsTheEarliestDayAheadSpeaks() =
        check(
            tuesday(
                "one paid row long ago, two ahead",
                "Invoice Due date\nINV-7 4 January 2027\nINV-8 3 February 2027\nINV-9 3 March 2027",
                "Due 2027-02-03",
                subject = "Your open invoices",
            ),
        )

    @Test
    fun aRowThatSaysItIsPaidOrWritesOnlyADocumentDayGivesNothing() =
        check(
            tuesday("paid", "Invoice Due date Status\nINV-7 3 February 2027 Paid"),
            tuesday("order table", "Order Order date\nB-221 4 February 2027"),
            tuesday("invoice date and a term", "Invoice date Due date\n4 February 2027 Net 14"),
            tuesday("a row with a date is no row of headings", "Due 2027 Price\nPlan 3 February 2027"),
        )

    @Test
    fun aWhenCellNeedsAVisitToBeNamed() =
        check(
            tuesday(
                "salon",
                "Your appointment is confirmed\nWhen Saturday, 16 January 2027, 11:15\nService Cut and blow dry",
                "Event 2027-01-16 11:15",
            ),
            tuesday(
                "maintenance",
                "When: Sunday 17 January 2027, 02:00 to 06:00\nWhat: database upgrade",
                subject = "Planned maintenance",
            ),
            tuesday(
                "water cut",
                "Quand : mardi 19 janvier 2027 de 9h à 12h",
                subject = "Coupure d'eau",
            ),
            tuesday(
                "parcel",
                "We're bringing your parcel\nWhen: Thursday 14 January 2027, 10:00",
            ),
            tuesday(
                "open talk",
                "A free talk for everyone who likes honey.\nWhen: Thursday 4 February 2027, 18:30\nNo need to book.",
                subject = "Join us for an evening about bees",
            ),
        )

    @Test
    fun anOrderOfSeatsOrTicketsSilencesNoTrip() =
        check(
            tuesday(
                "theatre order",
                "Vielen Dank für Ihre Bestellung.\nDie Zauberflöte\nSo 28.02.2027, 17:00 Uhr\n" +
                    "Grosses Haus, Parkett links, Reihe 9, Plätze 14 und 15",
                "Event 2027-02-28 17:00",
                subject = "Ihre Bestellung beim Stadttheater",
            ),
            tuesday(
                "concert order",
                "Order # 41-20983\nThe Paper Lanterns\nSat · Mar 20, 2027 · 8:00 PM\nSec 104, Row F, Seats 7 - 8",
                "Event 2027-03-20 20:00",
                subject = "You're going to The Paper Lanterns!",
            ),
            tuesday(
                "train order",
                "Votre e-billet est en pièce jointe.\nAller\nVendredi 22 janvier 2027\n18h07 Lyon Part-Dieu",
                "Event 2027-01-22 18:07",
                subject = "Confirmation de votre commande - Lyon Paris",
            ),
            tuesday(
                "parcel order",
                "Arrival\nFriday 22 January 2027",
                subject = "Your order",
            ),
        )

    @Test
    fun aStationOrATimeMayStandBeforeATripsDate() =
        check(
            tuesday(
                "time first",
                "London Paddington to Bath Spa\nDeparts: 09:30, Saturday 6 February 2027\nArrives: 10:46\n" +
                    "Advance Single train, Coach C, Seat 41",
                "Event 2027-02-06 09:30",
            ),
            tuesday(
                "station first",
                "Partenza: Milano Centrale, 23/01/2027 ore 08:20\nArrivo: Firenze, 23/01/2027 ore 10:15\n" +
                    "Treno 9521, carrozza 7",
                "Event 2027-01-23 08:20",
            ),
        )

    @Test
    fun theEarliestBillMayStandFarDownTheTable() {
        val rows = (21 downTo 13).joinToString("\n") { "INV-$it $it January 2027" }

        check(tuesday("ninth row", "Invoice Due date\n$rows", "Due 2027-01-13", subject = "Outstanding invoices"))
    }
}
