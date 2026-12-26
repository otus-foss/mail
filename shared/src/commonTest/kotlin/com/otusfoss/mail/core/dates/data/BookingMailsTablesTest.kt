package com.otusfoss.mail.core.dates.data

import kotlin.test.Test

/** Whole mails from restaurants and boat lines. */
class BookingMailsTablesTest {
    @Test
    fun restaurants() =
        checkMails(
            BookingMail(
                "Your table at Gasthaus zur Linde",
                ticket(table("2027-03-12T19:00:00+01:00"), "Friday 12 March 2027 at 19:00", "Table for 4"),
                "Event 2027-03-12 19:00",
            ),
            BookingMail(
                "Table confirmed",
                ticket(table("2027-03-12T19:00:00Z"), "Table for 4 on 12 March 2027 at 19:00", "Kitchen closes 22:00"),
                "Event 2027-03-12 19:00",
            ),
            BookingMail(
                "Deine Reservierung wurde storniert",
                ticket(table("2027-03-12T19:00:00+01:00"), "Schade!", "Vielleicht klappt es ein anderes Mal."),
                "off",
            ),
            BookingMail(
                "See you soon",
                ticket(
                    table("2027-03-12T19:00:00Z"),
                    "12 March 2027 at 19:00",
                    "You can cancel until 12:00 on 12 March 2027.",
                ),
                "Event 2027-03-12 19:00",
            ),
        )

    @Test
    fun boats() =
        checkMails(
            BookingMail(
                "Votre traversée",
                ticket(
                    """{"@type":"BoatReservation","reservationNumber":"BT-7",
                        "reservationFor":{"@type":"BoatTrip","departureTime":"2027-03-12T10:00:00Z"}}""",
                    "Vendredi 12 mars 2027",
                    "Embarquement 09:30",
                    "Départ 10:00",
                ),
                "Event 2027-03-12 10:00",
            ),
        )
}
