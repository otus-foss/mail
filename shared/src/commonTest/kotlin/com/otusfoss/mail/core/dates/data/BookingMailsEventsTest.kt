package com.otusfoss.mail.core.dates.data

import kotlin.test.Test

/** Whole mails from ticket shops, cinemas and theatres. */
class BookingMailsEventsTest {
    @Test
    fun tickets() =
        checkMails(
            BookingMail(
                "Order confirmation: The Paper Lanterns",
                ticket(
                    show("2027-03-12T20:00:00Z"),
                    "12 March 2027",
                    "Doors: 19:00",
                    "Start: 20:00",
                ),
                "Event 2027-03-12 20:00",
            ),
            BookingMail(
                "Your cinema tickets",
                ticket(
                    show("2027-03-12T20:00:00Z"),
                    "Order placed at 21:00",
                    "Screen 3, row F",
                    "12 March 2027, 20:00",
                ),
                "Event 2027-03-12 20:00",
            ),
            BookingMail(
                "Deine Tickets",
                ticket(
                    show("2027-03-12T19:30:00Z"),
                    "Freitag, 12. März 2027",
                    "Einlass 19:00 Uhr",
                    "Beginn 19:30 Uhr",
                ),
                "Event 2027-03-12 19:30",
            ),
            BookingMail(
                "Konzert abgesagt",
                ticket(
                    show("2027-03-12T20:00:00+01:00", CONFIRMED),
                    "Liebe Gäste,",
                    "das Konzert am 12. März 2027 findet nicht statt.",
                ),
                "off",
            ),
            BookingMail(
                "Three seats for you",
                ticket(
                    "[" + show("2027-03-12T20:00:00+01:00", number = "TK-1") + "," +
                        show("2027-03-12T20:00:00+01:00", number = "TK-2") + "," +
                        show("2027-03-12T20:00:00+01:00", number = "TK-3") + "]",
                    "12 March 2027, 20:00",
                    "Seats F1, F2, F3",
                ),
                "Event 2027-03-12 20:00",
            ),
        )

    @Test
    fun stamps() =
        checkMails(
            BookingMail(
                "Your ticket",
                ticket(show("20270312T200000"), "See you on 12 March 2027."),
                "Event 2027-03-12 20:00",
            ),
            BookingMail(
                "Ihr Ticket",
                ticket(show("12.03.2027 20:00"), "Wir freuen uns auf Sie."),
                "Event 2027-03-12 20:00",
            ),
            BookingMail(
                "Breakfast concert",
                ticket(show("2027-03-12T8:00"), "12 March 2027 at 8:00"),
                "Event 2027-03-12 08:00",
            ),
            BookingMail(
                "Your seat is booked",
                ticket(show("2027-03-12T20:00:00+01"), "12 March 2027, 20:00"),
                "Event 2027-03-12 20:00",
            ),
            BookingMail(
                "Booking received",
                ticket(
                    show(
                        "2027-03-12T20:00:00+01:00",
                        ""","reservationStatus":"https://schema.org/ReservationConfirmed/"""",
                    ),
                    "12 March 2027, 20:00",
                ),
                "Event 2027-03-12 20:00",
            ),
            BookingMail(
                "Your visit",
                ticket(show("next Friday"), "Your appointment on 12 March 2027 at 20:00 is confirmed."),
                "Event 2027-03-12 20:00",
            ),
            BookingMail(
                "Ihr Besuch bei uns",
                ticket(show("2027-13-40T99:00"), "Ihr Termin am 12. März 2027 um 20:00 Uhr ist bestätigt."),
                "Event 2027-03-12 20:00",
            ),
            BookingMail(
                "Event cancelled",
                ticket(show("", CANCELLED), "We are sorry, the show will not take place."),
                "off",
            ),
        )
}
