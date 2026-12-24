package com.otusfoss.mail.core.dates.data

import com.otusfoss.mail.core.dates.domain.FoundDates
import kotlinx.datetime.TimeZone
import kotlin.test.assertEquals

/**
 * A whole mail with booking data and what a reader of it should see, such as
 * "Event 2027-03-12 20:00"; several dates are joined by ", ", each booking called off adds "off",
 * and "" is nothing.
 */
internal class BookingMail(
    val subject: String,
    val html: String,
    val expected: String,
)

/** Reports every mail that reads wrongly at once. All arrive on Wednesday 20 January 2027. */
internal fun checkMails(vararg mails: BookingMail) {
    val reader = MailDateReader(zone = { TimeZone.of("Europe/Zurich") })
    val wrong =
        mails.mapNotNull { mail ->
            val email = dateMail(html = mail.html, subject = mail.subject, receivedAt = "2027-01-20T09:00:00Z")
            val found = reader.read(email).shown()
            "${mail.subject}: expected '${mail.expected}', read '$found'".takeIf { found != mail.expected }
        }
    assertEquals("", wrong.joinToString("\n"))
}

private fun FoundDates.shown(): String {
    val given = dates.map { listOfNotNull(it.kind.name, it.day, it.time).joinToString(" ") }
    return (given + calledOff.map { "off" }).joinToString()
}

/** A mail as a shop lays it out: [data] in the head, and each of the [lines] in a table row. */
internal fun ticket(
    data: String,
    vararg lines: String,
): String {
    val rows = lines.joinToString("\n") { "<tr><td style=\"padding:4px\">$it</td></tr>" }
    return """
        <!DOCTYPE html><html><head><meta charset="utf-8">
        <script type="application/ld+json">$data</script></head>
        <body><table width="600">
        $rows
        </table></body></html>
        """
}

private fun reservation(
    type: String,
    number: String,
    thing: String,
    more: String,
) = """{"@context":"https://schema.org","@type":"$type","reservationNumber":"$number",
    "underName":{"@type":"Person","name":"Robin Muster"},"reservationFor":$thing$more}"""

internal fun flight(
    number: String,
    depart: String,
    arrive: String,
    more: String = "",
) = reservation(
    "FlightReservation",
    "QX7K2M",
    """{"@type":"Flight","flightNumber":"$number","airline":{"@type":"Airline","name":"Example Air","iataCode":"ZZ"},
        "departureAirport":{"@type":"Airport","iataCode":"ZRH"},"arrivalAirport":{"@type":"Airport","iataCode":"VIE"},
        "departureTime":"$depart","arrivalTime":"$arrive"}""",
    more,
)

internal fun train(
    depart: String,
    arrive: String,
    more: String = "",
) = reservation(
    "TrainReservation",
    "TR-5518",
    """{"@type":"TrainTrip","trainNumber":"IC 712","departureStation":{"@type":"TrainStation","name":"Aarstadt"},
        "arrivalStation":{"@type":"TrainStation","name":"Bergdorf"},
        "departureTime":"$depart","arrivalTime":"$arrive"}""",
    more,
)

internal fun stay(
    checkin: String,
    checkout: String,
    more: String = "",
) = reservation(
    "LodgingReservation",
    "HS-2041",
    """{"@type":"LodgingBusiness","name":"Hotel Seeblick"}""",
    ""","checkinTime":"$checkin","checkoutTime":"$checkout"$more""",
)

internal fun show(
    start: String,
    more: String = "",
    number: String = "TK-99",
) = reservation(
    "EventReservation",
    number,
    """{"@type":"MusicEvent","name":"The Paper Lanterns","startDate":"$start"}""",
    more,
)

internal fun table(
    start: String,
    more: String = "",
) = reservation(
    "FoodEstablishmentReservation",
    "R-310",
    """{"@type":"FoodEstablishment","name":"Gasthaus zur Linde"}""",
    ""","startTime":"$start","partySize":"4"$more""",
)

internal fun car(
    pickup: String,
    dropoff: String,
    more: String = "",
) = reservation(
    "RentalCarReservation",
    "CAR-88",
    """{"@type":"RentalCar","name":"Compact car"}""",
    ""","pickupTime":"$pickup","dropoffTime":"$dropoff"$more""",
)

internal const val CANCELLED = ""","reservationStatus":"https://schema.org/ReservationCancelled""""
internal const val CONFIRMED = ""","reservationStatus":"https://schema.org/ReservationConfirmed""""
