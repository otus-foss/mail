package com.otusfoss.mail.core.dates.data

import kotlin.test.Test

/** Whole mails from hotels and car rentals. */
class BookingMailsStaysTest {
    @Test
    fun hotels() =
        checkMails(
            BookingMail(
                "Your reservation at Hotel Seeblick",
                ticket(
                    stay("2027-03-12", "2027-03-14"),
                    "Arrival: Friday 12 March 2027",
                    "Departure: Sunday 14 March 2027",
                ),
                "Event 2027-03-12",
            ),
            BookingMail(
                "Booking confirmation HS-2041",
                ticket(
                    stay("2027-03-12T15:00:00+01:00", "2027-03-14T11:00:00+01:00"),
                    "Check-in: 12 March 2027 from 15:00",
                    "Check-out: 14 March 2027 until 11:00",
                ),
                "Event 2027-03-12 15:00",
            ),
            BookingMail(
                "We look forward to your stay",
                ticket(
                    stay("2027-03-11T23:00:00Z", "2027-03-14T10:00:00Z"),
                    "Enjoy free cancellation until 11 March 2027.",
                    "",
                    "",
                    "Your stay",
                    "Check-in 12 March 2027",
                ),
                "Event 2027-03-12",
            ),
            BookingMail(
                "Your stay is booked",
                ticket(
                    stay("2027-03-12T15:00:00Z", "2027-03-14T11:00:00Z"),
                    "Check-in: Fri, 12 March 2027 from 15:00",
                    "Check-out: Sun, 14 March 2027 until 11:00",
                ),
                "Event 2027-03-12 15:00",
            ),
            BookingMail(
                "About your booking",
                ticket(
                    stay("2027-03-12", "2027-03-14", CONFIRMED),
                    "Sorry, your booking was cancelled.",
                    "No charge was made.",
                ),
                "off",
            ),
            BookingMail(
                "Buchung bestätigt: Hotel Seeblick",
                ticket(
                    stay("2027-03-12T15:00:00+01:00", "2027-03-14T11:00:00+01:00"),
                    "Anreise: 12.03.2027 ab 15:00 Uhr",
                    "Kostenlose Stornierung bis 08.03.2027.",
                ),
                "Event 2027-03-12 15:00",
            ),
        )

    @Test
    fun rentalCars() =
        checkMails(
            BookingMail(
                "Your rental car is reserved",
                ticket(
                    car("2027-03-12T10:00:00+01:00", "2027-03-15T10:00:00+01:00"),
                    "Pick-up: 12 March 2027, 10:00",
                    "Drop-off: 15 March 2027, 10:00",
                ),
                "Event 2027-03-12 10:00",
            ),
            BookingMail(
                "Rental confirmation CAR-88",
                ticket(
                    car("2027-03-12T10:00:00Z", "2027-03-15T10:00:00Z"),
                    "Pick-up: 12 March 2027, 10:00",
                    "Vienna airport, hall 1",
                    "Drop-off: 15 March 2027, 10:00",
                ),
                "Event 2027-03-12 10:00",
            ),
            BookingMail(
                "Ready for your trip",
                ticket(
                    car("2027-03-12T10:00:00Z", "2027-03-15T10:00:00Z"),
                    "Pick-up: 12 March 2027 at 10:00",
                    "Desk open 07:00 - 23:00",
                    "Bring your licence and a card.",
                ),
                "Event 2027-03-12 10:00",
            ),
        )
}
