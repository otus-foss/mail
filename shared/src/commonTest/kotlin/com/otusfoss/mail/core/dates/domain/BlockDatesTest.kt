package com.otusfoss.mail.core.dates.domain

import kotlin.test.Test

/** A day and its time set out as labels and values, however the rows are ordered. */
class BlockDatesTest {
    @Test
    fun aStartBeatsTheDoorsInEveryLanguage() =
        check(
            mail(
                "Your tickets",
                "Date: 12 March 2027\nWhat: Lantern Quartet\nDoors: 19:00\nStart: 20:15",
                "Event 2027-03-12 20:15",
            ),
            mail(
                "Deine Tickets",
                "Veranstaltung: Laternen Quartett\nEinlass: 19:00 Uhr\nDatum: Fr, 12.03.2027\nBeginn: 20:15 Uhr",
                "Event 2027-03-12 20:15",
            ),
            mail(
                "Vos billets",
                "Spectacle : Quatuor des Lanternes\nDate : 12 mars 2027\nDébut : 20h15\nPortes : ouvertes",
                "Event 2027-03-12 20:15",
            ),
            mail(
                "I tuoi biglietti",
                "Spettacolo: Quartetto delle Lanterne\nData\n12 marzo 2027\nInizio\n20:15",
                "Event 2027-03-12 20:15",
            ),
        )

    @Test
    fun valuesMayStandInCellsBesideOrUnderTheirLabels() =
        check(
            DateCase(
                "beside",
                table("Reference|GW7", "Appointment date|28 January 2027", "Appointment time|09:15", "Centre|Quay 2"),
                "Event 2027-01-28 09:15",
                subject = "Your appointment",
            ),
            DateCase(
                "under",
                table("Performance|Date|Time|Seats", "Orchard|Saturday 20 March 2027|2:30pm|F12"),
                "Event 2027-03-20 14:30",
                subject = "Order confirmation 1099",
            ),
            DateCase(
                "the first row of the day",
                table("Halt|Datum|Zeit|Gleis", "Aadorf|29.01.2027|ab 08:32|5", "Buchs|29.01.2027|an 12:58|2"),
                "Event 2027-01-29 08:32",
                subject = "Deine Buchung",
            ),
            DateCase(
                "times under a trip's day",
                table("Hinflug Samstag, 3. April 2027", "10:25|Zürich|HV 212", "13:05|Palma|"),
                "Event 2027-04-03 10:25",
                subject = "Ihre Reise",
            ),
        )

    @Test
    fun otherMattersPrintTheSameRows() =
        check(
            mail("Your receipt", "Date: 29 January 2027\nTime: 14:03\nTable service\nTotal: £18.20"),
            mail("Your delivery", "Delivery\nDate: 29 January 2027\nTime: 14:00\nSeat cushion, 1 x"),
            mail("New sign-in", "A new sign-in to your booking portal\nDate: 29 January 2027\nTime: 14:00"),
            mail("Umfrage", "Ihre Meinung zum Konzert\nDatum: 29.01.2027\nZeit: 14:00 Uhr\nUmfrage beginnt"),
            mail("Maintenance", "Venue system maintenance\nDate: 29 January 2027\nTime: 22:00"),
            mail("Minutes", "Date: 29 January 2027\nTime: 14:00\nPresent: everyone"),
            mail("Ticket 4411 updated", "Date: 29 January 2027\nTime: 19:00\nOwner: Sam"),
        )
}
