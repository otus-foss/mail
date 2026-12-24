package com.otusfoss.mail.core.dates.data

import com.otusfoss.mail.core.messages.data.hasType
import kotlinx.serialization.json.JsonObject

/**
 * When and what one reservation says: its start and end as written, its title, and the [leg] of a
 * trip it is, which with the reservation number tells the same booking in a later mail. It is
 * [unreadable] when it writes a start that cannot be read.
 */
internal data class Booked(
    val start: Stamp?,
    val end: Stamp?,
    val title: String?,
    val leg: String?,
    val unreadable: Boolean = false,
)

/** The schema.org reservations that count, by the name of their type. */
internal enum class ReservationType(
    /** Whether it goes from one place to another. */
    val isTrip: Boolean = false,
) {
    EventReservation,
    FlightReservation(isTrip = true),
    TrainReservation(isTrip = true),
    BusReservation(isTrip = true),
    BoatReservation(isTrip = true),
    LodgingReservation,
    FoodEstablishmentReservation,
    RentalCarReservation,
    TaxiReservation,
}

internal fun reservationType(item: JsonObject): ReservationType? =
    ReservationType.entries.firstOrNull {
        item.hasType(it.name)
    }

internal fun JsonObject.booked(type: ReservationType): Booked {
    val thing = child("reservationFor") ?: JsonObject(emptyMap())
    return when (type) {
        ReservationType.EventReservation -> thing.span("startDate", "endDate", thing.title("name"))
        ReservationType.FlightReservation -> thing.trip("Airport", "Time").copy(leg = thing.flight())
        ReservationType.TrainReservation -> thing.trip("Station", "Time").copy(leg = thing.number("trainNumber"))
        ReservationType.BusReservation -> thing.trip("BusStop", "Time").copy(leg = thing.number("busNumber"))
        ReservationType.BoatReservation -> thing.trip("BoatTerminal", "Time")
        ReservationType.LodgingReservation -> stay(thing.title("name"))
        ReservationType.FoodEstablishmentReservation -> span("startTime", "endTime", thing.title("name"))
        ReservationType.RentalCarReservation -> span("pickupTime", "dropoffTime", car(thing))
        ReservationType.TaxiReservation -> span("pickupTime", end = null, taxi(thing))
    }
}

private fun JsonObject.span(
    start: String,
    end: String?,
    title: String?,
) = Booked(stamp(start), end?.let { stamp(it) }, title, leg = null, unreadable = unreadable(start))

private fun JsonObject.trip(
    place: String,
    time: String,
): Booked {
    val from = one("departure$place").placeName()
    val to = one("arrival$place").placeName()
    return span("departure$time", "arrival$time", route(from, to))
}

private fun JsonObject.stay(title: String?) =
    Booked(
        stamp("checkinTime", "checkinDate"),
        stamp("checkoutTime", "checkoutDate"),
        title,
        leg = null,
        unreadable = unreadable("checkinTime", "checkinDate"),
    )

private fun JsonObject.car(thing: JsonObject) = thing.title("name") ?: thing.child("rentalCompany")?.title("name")

private fun JsonObject.taxi(thing: JsonObject) =
    thing.title("name") ?: thing.child("provider")?.title("name") ?: child("provider")?.title("name")

/**
 * The digits of a flight's number, without the airline's code and leading zeros, so that "LX 318",
 * "LX0318", and "318" are one leg.
 */
private fun JsonObject.flight(): String? {
    val code = (child("airline") ?: child("provider"))?.number("iataCode").orEmpty()
    return number("flightNumber")
        ?.removePrefix(code)
        ?.replaceFirst(AIRLINE_CODE, "")
        ?.filter { it.isDigit() }
        ?.trimStart('0')
        ?.ifEmpty { null }
}

/** Two or three letters, or a letter with a digit, in front of a flight's number. */
private val AIRLINE_CODE = Regex("""^(?:[a-z]{2,3}|[a-z]\d|\d[a-z])(?=\d)""")
