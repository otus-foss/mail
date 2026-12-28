package com.otusfoss.mail.core.dates.domain

import kotlin.test.Test

/** A day and its time set out as labels and values, however the rows are ordered. */
class BlockDatesTest {
    @Test
    fun aFormsLabelsDotsAndPartOfTheDayAreRead() =
        check(
            mail(
                "Promemoria di prenotazione",
                "Data .............. LUNEDI' 22 FEBBRAIO 2027\nOra ............... 11:50",
                "Event 2027-02-22 11:50",
            ),
            mail(
                "Fiche de rendez-vous",
                "Jour\tLundi 22 février 2027\nHeure\t08 h 45",
                "Event 2027-02-22 08:45",
            ),
            mail(
                "Terminbestätigung",
                "Datum\tMontag, 22. Februar 2027\nZeitfenster\tvormittags, 08.00 - 12.00 Uhr",
                "Event 2027-02-22 08:00 240m",
            ),
            mail(
                "Ihr Eintritt ins Spital",
                "Eintritt\tMontag, 22. Februar 2027\tZeit\t07.30 Uhr",
                "Event 2027-02-22 07:30",
            ),
        )

    @Test
    fun aReceiptNamesTheDayItArrivesWithNoLabel() =
        check(
            mail("Your receipt", "Ride of Wednesday 20 January 2027\nDeparture: 06:12\nArrival: 06:39\nTotal 43.50"),
            mail("Votre reçu", "Course du mercredi 20 janvier 2027\nDépart : 06:12\nArrivée : 06:39\nTotal 43,50"),
        )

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
    fun aDepartureNeedsNoWordOfTimeAndMayNameItsStation() =
        check(
            mail("Your e-ticket", "Date of travel: 2 February 2027\nDepart: Wenlow 07.52", "Event 2027-02-02 07:52"),
            mail("Ihr Billett", "Reisedatum: 26.02.2027\nAbfahrt: 16.34 Aadorf, Gleis 3", "Event 2027-02-26 16:34"),
            mail("Votre billet", "Date : 19 février 2027\nDépart : 17h46, Aubry", "Event 2027-02-19 17:46"),
            mail("Il tuo biglietto", "Partenza\n30 luglio 2027\nOra\n22:00", "Event 2027-07-30 22:00"),
            mail(
                "Your tickets",
                "Departs  Sat 13 Feb 2027  06:55\nDeparts  Sat 20 Feb 2027  18:30",
                "Event 2027-02-13 06:55",
            ),
        )

    @Test
    fun aTimeMayStandBesideTheDayOrAloneUnderIt() =
        check(
            mail(
                "Your booking",
                "First session: Tuesday 7 September 2027, 6.30 - 8.30pm\nClass of ten",
                "Event 2027-09-07 18:30 120m",
            ),
            mail("Your tickets", "When: Saturday 27 March 2027,\n7.45pm\nSeats: C14", "Event 2027-03-27 19:45"),
            mail(
                "Carfahrt",
                "Wir fahren am 4. Dezember 2027 an den Markt.\nAbfahrt: 07.00 Uhr",
                "Event 2027-12-04 07:00",
            ),
        )

    @Test
    fun aNoticeWithATimeBesideItsDayIsNoVisit() =
        check(
            mail("Warehouse sale", "Date: Saturday 23 January 2027, 9:00\nNo appointment needed!"),
            mail("Power cut", "Date: Saturday 23 January 2027, 09:00\nDuring this visit we replace a cable."),
            mail("Blood drive", "Date: Saturday 23 January 2027, 10:00\nBook your appointment online."),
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

    @Test
    fun aSupportCaseOrASignInNamedAtTheTopIsNoVisit() =
        check(
            mail(
                "Update",
                "Ticket #34710\nHello Ruby\nTech team\nSystem event\nDiagnostics\nDate: 12 March 2027\nTime: 10:30",
            ),
            mail(
                "Update",
                "New sign-in to your booking portal\nHello Ruby\nThis is an alert.\nWe noticed activity.\n" +
                    "Details below\nDate: 12 March 2027\nTime: 09:30",
            ),
        )

    @Test
    fun ofTwoTripEndsSideBySideTheFirstCellSpeaks() =
        check(
            DateCase(
                "English",
                table("Pick-up|Drop-off", "Fri, Jul 2, 2027<br>9:30 AM|Fri, Jul 9, 2027<br>5:00 PM"),
                "Event 2027-07-02 09:30",
            ),
            DateCase(
                "German",
                table("Abholung|Rückgabe", "Fr, 02.07.2027<br>09:30 Uhr|Fr, 09.07.2027<br>17:00 Uhr"),
                "Event 2027-07-02 09:30",
            ),
            DateCase(
                "French",
                table("Départ|Retour", "vendredi 2 juillet 2027<br>09h30|vendredi 9 juillet 2027<br>17h00"),
                "Event 2027-07-02 09:30",
            ),
            DateCase(
                "Italian",
                table("Ritiro|Riconsegna", "2 luglio 2027<br>09:30|9 luglio 2027<br>17:00"),
                "Event 2027-07-02 09:30",
            ),
            DateCase(
                "headings of something else",
                table("Ordered|Updated", "Fri, Jul 2, 2027<br>9:30 AM|Fri, Jul 9, 2027<br>5:00 PM"),
            ),
        )

    @Test
    fun aDepartureIsReadPastItsPlatformOrTerminal() =
        check(
            mail(
                "Your train booking",
                "Date: 12 March 2027\nDeparture: London Euston, platform 8, 09:32\nArrival: Glasgow Central, 14:02",
                "Event 2027-03-12 09:32",
            ),
            mail(
                "Your flight",
                "Date: 12 March 2027\nDeparture: Zurich (ZRH), Terminal 2, 09:20\nArrival: London, Terminal 5, 10:05",
                "Event 2027-03-12 09:20",
            ),
            mail(
                "Ihre Reise",
                "Datum: 12.03.2027\nAbfahrt: Zürich HB, Gleis 8, 09:32\nAnkunft: Bern, Gleis 3, 10:28",
                "Event 2027-03-12 09:32",
            ),
        )

    @Test
    fun aJourneysArrivalIsNoStartAndAVisitsIs() =
        check(
            mail("Your flight", "Date: 12 March 2027\nDeparture: TBA\nArrival: 17:40", "Event 2027-03-12"),
            mail("Your flight", "Date: 12 March 2027\nFrom: Zurich\nArrival: 17:40", "Event 2027-03-12"),
            mail("Your appointment", "Date: 12 March 2027\nArrival: 10:00 - 12:00", "Event 2027-03-12 10:00 120m"),
            mail(
                "Your flight",
                "Departure date: 12 March 2027\nArrival date: 12 March 2027, 17:40",
                "Event 2027-03-12",
            ),
            mail("Ihre Reise", "Abfahrt: 12.03.2027\nAnkunft: 12.03.2027, 17:40", "Event 2027-03-12"),
        )
}
