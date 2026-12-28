package com.otusfoss.mail.core.dates.domain

import kotlin.test.Test

/** A block's hour under the other words a sender labels it with. */
class HourLabelDatesTest {
    @Test
    fun aMeetingTimeOrAWindowIsTheHour() =
        check(
            mail("Anmeldung bestätigt", "Datum: 26. Juni 2027\nTreffpunkt: 06.30 Uhr", "Event 2027-06-26 06:30"),
            mail(
                "Inscription confirmée",
                "Date : 13 février 2027\nHoraire : de 9h à 16h30",
                "Event 2027-02-13 09:00 450m",
            ),
            mail("Booking confirmed", "Date: 10 July 2027\nGates open: 11am", "Event 2027-07-10 11:00"),
            mail("Iscrizione confermata", "Data: 8 maggio 2027\nRitrovo: ore 9:15", "Event 2027-05-08 09:15"),
        )

    @Test
    fun theHoursOfAnOfficeOrOfAShowOnSaleAreNone() =
        check(
            mail("Inscription confirmée", "Date : 13 février 2027\nHoraires d'ouverture : de 9h à 12h"),
            mail("Newsletter", "Date: 13 February 2027\nGates open: 11am\nBook your tickets now."),
        )

    @Test
    fun whatTheReaderHadOrderedIsNoOrder() =
        check(
            mail(
                "Inscription confirmée",
                "Date : 13 février 2027\nHoraire : 9h\nSi vous l'aviez commandé, le manuel vous attend.",
                "Event 2027-02-13 09:00",
            ),
        )

    @Test
    fun aTimeRightUnderTheDayIsItsStart() =
        check(
            mail("Ihre Kursanmeldung", "Kursbeginn: 03.02.2027\nZeit: 18:15", "Event 2027-02-03 18:15"),
            mail(
                "Your appointment is confirmed",
                "Your appointment is confirmed\nSaturday, 6 February 2027\n11:15 AM",
                "Event 2027-02-06 11:15",
            ),
        )

    @Test
    fun anOutboundHeadingLeadsToTheDayBelowIt() =
        check(
            mail(
                "Your flight booking",
                "Outbound: London Gatwick (LGW) to Lisbon (LIS)\nFri 12 Mar 2027, 07:05\n" +
                    "Return: Lisbon (LIS) to London Gatwick (LGW)\nMon 15 Mar 2027, 18:20",
                "Event 2027-03-12 07:05",
            ),
        )

    @Test
    fun aDistanceBehindTheHourIsNoMinutes() =
        check(
            mail("Ihr Termin", "Ihr Termin ist am 12. März 2027 um 10 Uhr 12 km von hier.", "Event 2027-03-12 10:00"),
        )
}
