package com.otusfoss.mail.feature.read.data

import com.otusfoss.core.jmap.calendars.CalendarEvent
import com.otusfoss.core.jmap.calendars.bareAddress
import com.otusfoss.core.jmap.calendars.isCancellation
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/**
 * This file's event as far as a mail from [sender] may speak for it. Only the organizer asks for an
 * answer, and changes or calls off an event that somebody organizes. From anyone else an organized
 * [stored] event stays as the calendar holds it, and any other file is an event to keep, without guests.
 */
internal fun CalendarEvent.toldBy(
    sender: String,
    stored: CalendarEvent?,
): CalendarEvent {
    val leader = stored?.organizer
    return when {
        isLedBy(sender) && (leader == null || stored.isLedBy(sender)) -> this
        leader != null -> CalendarEvent(JsonObject(stored.json + PUBLISHED))
        isCancellation -> CalendarEvent(json.withoutGuests())
        else -> CalendarEvent(JsonObject(json.withoutGuests() + PUBLISHED))
    }
}

private fun CalendarEvent.isLedBy(address: String): Boolean =
    organizer?.bareAddress()?.ifEmpty { null }.equals(address, ignoreCase = true)

/** Also out of the changed dates of a series, which can name guests of their own. */
private fun JsonObject.withoutGuests(): JsonObject =
    JsonObject(
        filterKeys { it.substringBefore('/') !in GUESTS }
            .mapValues { (name, value) -> if (name == OVERRIDES) value.eachWithoutGuests() else value },
    )

private fun JsonElement.eachWithoutGuests(): JsonElement =
    if (this is JsonObject) JsonObject(mapValues { (it.value as? JsonObject)?.withoutGuests() ?: it.value }) else this

private val GUESTS = setOf("participants", "organizerCalendarAddress")
private val PUBLISHED = "method" to JsonPrimitive("publish")
private const val OVERRIDES = "recurrenceOverrides"
