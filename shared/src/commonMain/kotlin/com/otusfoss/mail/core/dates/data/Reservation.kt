package com.otusfoss.mail.core.dates.data

import com.otusfoss.mail.core.messages.data.hasType
import com.otusfoss.mail.core.messages.data.text
import com.otusfoss.mail.core.messages.data.values
import kotlinx.serialization.json.JsonObject

/** One reservation of a kind that counts: the item, its number, and whether it stands. */
internal class Reservation(
    val item: JsonObject,
    val type: ReservationType,
    val number: String?,
    val status: BookingStatus,
) {
    val booked: Booked by lazy { item.booked(type) }

    /** The number with the leg of the trip, or with the title when the leg has no number; null without either. */
    val key: String?
        get() = number?.let { number -> (booked.leg ?: booked.title?.lowercase())?.let { "$number|$it" } }
}

/** This reservation, or those inside a package, which share its number and status unless they say more. */
internal fun JsonObject.reservations(
    inherited: BookingStatus = BookingStatus.Counts,
    packageNumber: String? = null,
): Sequence<Reservation> {
    val number = reservationNumber() ?: packageNumber
    val status = maxOf(inherited, reservationStatus())
    if (!hasType("ReservationPackage")) return perEntry().mapNotNull { it.reservation(status, number) }
    return this["subReservation"]
        .values()
        .asSequence()
        .filterIsInstance<JsonObject>()
        .flatMap { it.reservations(status, number) }
}

/** This item once for each thing its `reservationFor` names, such as both flights of a return. */
private fun JsonObject.perEntry(): Sequence<JsonObject> {
    val entries = this["reservationFor"].values().filterIsInstance<JsonObject>().distinct()
    if (entries.isEmpty()) return sequenceOf(this)
    return entries.asSequence().map { JsonObject(this + ("reservationFor" to it)) }
}

/** This item as one reservation of a kind that counts, called off too when its event is. */
private fun JsonObject.reservation(
    status: BookingStatus,
    number: String?,
): Reservation? {
    val type = reservationType(this) ?: return null
    val event = child("reservationFor")?.eventStatus() ?: BookingStatus.Counts
    return Reservation(this, type, number, maxOf(status, event))
}

private fun JsonObject.reservationNumber(): String? =
    sequenceOf("reservationNumber", "reservationId").firstNotNullOfOrNull { name ->
        one(name)
            .text()
            ?.filterNot { it.isWhitespace() }
            ?.uppercase()
            ?.take(NUMBER_LIMIT)
            ?.ifEmpty { null }
    }
