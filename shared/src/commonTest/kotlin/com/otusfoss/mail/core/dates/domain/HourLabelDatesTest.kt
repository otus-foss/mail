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
}
