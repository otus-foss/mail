package com.otusfoss.mail.core.dates.data

import kotlin.test.Test

/** Whole mails about flights and trains, as airlines and railways send them. */
class BookingMailsTripsTest {
    @Test
    fun flights() =
        checkMails(
            BookingMail(
                "Your booking QX7K2M is confirmed",
                ticket(
                    "[" + flight("ZZ 318", "2027-03-12T07:10:00+01:00", "2027-03-12T08:35:00+01:00") + "," +
                        flight("ZZ 319", "2027-03-15T18:20:00+01:00", "2027-03-15T19:45:00+01:00") + "]",
                    "Outbound Fri 12 March 2027",
                    "07:10 Zurich - 08:35 Vienna",
                    "Return Mon 15 March 2027",
                    "18:20 Vienna - 19:45 Zurich",
                ),
                "Event 2027-03-12 07:10, Event 2027-03-15 18:20",
            ),
            BookingMail(
                "Your trip to Vienna",
                ticket(
                    "[" + flight("ZZ318", "2027-03-12T07:10:00Z", "2027-03-12T08:35:00Z") + "," +
                        flight("ZZ319", "2027-03-13T18:20:00Z", "2027-03-13T19:45:00Z") + "]",
                    "12.03.2027 07:10 ZRH - VIE 08:35",
                    "13.03.2027 18:20 VIE - ZRH 19:45",
                ),
                "Event 2027-03-12 07:10, Event 2027-03-13 18:20",
            ),
            BookingMail(
                "E-ticket receipt",
                ticket(
                    flight("ZZ 318", "2027-04-02T05:10:00Z", "2027-04-02T06:35:00Z", CONFIRMED),
                    "Fri 2 April 2027",
                    "Departure Zurich 07:10",
                    "Arrival Vienna 08:35",
                ),
                "Event 2027-04-02 07:10",
            ),
            BookingMail(
                "Check in for your flight",
                ticket(
                    flight("ZZ 318", "2027-03-12T07:10:00Z", "2027-03-12T08:35:00Z"),
                    "Friday, 12 March 2027",
                    "Boarding 06:40",
                    "Departure 07:10, arrival 08:35",
                ),
                "Event 2027-03-12 07:10",
            ),
            BookingMail(
                "Travel information for your flight",
                ticket(
                    flight("ZZ 402", "2027-07-09T18:00:00Z", "2027-07-09T20:00:00Z"),
                    "Friday 9 July 2027",
                    "Check-in desk open until 18:00",
                    "Gate closes 19:00",
                    "ZRH - VIE",
                    "20:00 - 22:00",
                ),
                "Event 2027-07-09",
            ),
            BookingMail(
                "Important: your booking QX7K2M",
                ticket(
                    flight("ZZ 318", "2027-03-12T07:10:00+01:00", "2027-03-12T08:35:00+01:00", CANCELLED),
                    "Flight ZZ 318 on 12 March 2027 was cancelled.",
                    "We are sorry for the trouble.",
                ),
                "off",
            ),
            BookingMail(
                "Your flight has been cancelled",
                ticket(
                    flight("ZZ 318", "2027-03-12T07:10:00+01:00", "2027-03-12T08:35:00+01:00"),
                    "Dear Robin,",
                    "Flight ZZ 318 on 12 March 2027 will not operate.",
                ),
                "off",
            ),
            BookingMail(
                "Your flight has been rescheduled",
                ticket(
                    flight("ZZ 318", "2027-03-12T09:40:00+01:00", "2027-03-12T11:05:00+01:00"),
                    "Your flight was moved.",
                    "New departure: 12 March 2027, 09:40",
                ),
                "Event 2027-03-12 09:40",
            ),
            BookingMail(
                "An update on your booking",
                ticket(
                    flight("ZZ 318", "2027-03-12T07:10:00+01:00", "2027-03-12T08:35:00+01:00"),
                    "One of your tickets was cancelled.",
                    "Your other ticket for 12 March 2027 stays as it is.",
                ),
                "Event 2027-03-12 07:10",
            ),
        )

    @Test
    fun trains() =
        checkMails(
            BookingMail(
                "Dein Online-Ticket",
                ticket(
                    train("2027-02-05T08:02:00+01:00", "2027-02-05T09:30:00+01:00"),
                    "Deine Fahrt am 05.02.2027",
                    "Aarstadt ab 08:02",
                    "Bergdorf an 09:30",
                ),
                "Event 2027-02-05 08:02",
            ),
            BookingMail(
                "Deine Buchungsbestätigung",
                ticket(
                    train("2027-02-05T08:02:00Z", "2027-02-05T09:30:00Z"),
                    "Freitag, 05.02.2027, Abfahrt um 08.02 Uhr",
                    "Du kannst dein Ticket bis 04.02.2027 kostenlos stornieren.",
                ),
                "Event 2027-02-05 08:02",
            ),
            BookingMail(
                "Votre train a été annulé",
                ticket(
                    train("2027-02-05T08:02:00+01:00", "2027-02-05T09:30:00+01:00"),
                    "Bonjour,",
                    "Le train du 5 février 2027 ne circulera pas.",
                ),
                "off",
            ),
            BookingMail(
                "Il tuo biglietto",
                ticket(
                    train("2027-02-05T07:02:00Z", "2027-02-05T08:30:00Z"),
                    "Ordine effettuato il 20 gennaio 2027 alle ore 21:00",
                    "Grazie per il tuo acquisto.",
                    "Partenza venerdì 5 febbraio 2027 alle ore 08:02",
                ),
                "Event 2027-02-05 08:02",
            ),
        )
}
