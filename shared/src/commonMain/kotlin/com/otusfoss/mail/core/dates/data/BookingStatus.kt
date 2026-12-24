package com.otusfoss.mail.core.dates.data

import com.otusfoss.mail.core.messages.data.text
import com.otusfoss.mail.core.messages.data.values
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject

/** Whether a booking stands. Ordered so that the greatest of several is the one that holds. */
internal enum class BookingStatus {
    Counts,

    /** Pending, on hold, or a status nothing is known about: no date, and nothing called off. */
    Unsure,
    CalledOff,
}

/** A reservation's own `reservationStatus`; one without a status counts. */
internal fun JsonObject.reservationStatus(): BookingStatus = status("reservationStatus", CONFIRMED, CANCELLED)

/** The `eventStatus` of what is booked; a moved event counts with the date it now states. */
internal fun JsonObject.eventStatus(): BookingStatus = status("eventStatus", GOES_AHEAD, EVENT_OFF)

private fun JsonObject.status(
    property: String,
    confirmed: Set<String>,
    calledOff: Set<String>,
): BookingStatus {
    val stated = this[property]?.takeUnless { it is JsonNull } ?: return BookingStatus.Counts
    // Written as a name or an address, such as `http://schema.org/ReservationConfirmed`.
    val names =
        stated.values().map { value ->
            value
                .text()
                .orEmpty()
                .trim()
                .trimEnd('/')
                .substringAfterLast('/')
                .substringAfterLast(':')
                .lowercase()
        }
    return when {
        names.any { it in calledOff } -> BookingStatus.CalledOff
        names.isNotEmpty() && names.all { it in confirmed } -> BookingStatus.Counts
        else -> BookingStatus.Unsure
    }
}

private val CONFIRMED = setOf("reservationconfirmed", "confirmed")
private val CANCELLED = setOf("reservationcancelled", "reservationcanceled", "cancelled", "canceled")
private val GOES_AHEAD = setOf("eventscheduled", "eventrescheduled", "eventmovedonline")
private val EVENT_OFF = setOf("eventcancelled", "eventcanceled", "eventpostponed")
