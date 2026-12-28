package com.otusfoss.mail.feature.read.data

import com.otusfoss.core.jmap.calendars.CalendarEvent
import com.otusfoss.core.jmap.calendars.InvitationFile
import com.otusfoss.core.jmap.calendars.ParticipantIdentity
import com.otusfoss.core.jmap.calendars.bareAddress
import com.otusfoss.core.jmap.calendars.isCancellation
import com.otusfoss.core.jmap.calendars.isRequest
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/**
 * This file's event as far as a mail from [sender] may speak for it. Only the organizer changes or
 * calls off an event that somebody organizes. Anyone may pass on an organizer's request to the user,
 * one of [identities], since the answer goes to that organizer: for an event no calendar holds yet, or
 * for the [stored] one of that organizer, as the calendar holds it. Else an organized [stored] event
 * stays as it is, and any other file is an event to keep, without guests.
 */
internal fun CalendarEvent.toldBy(
    sender: String,
    stored: CalendarEvent?,
    identities: List<ParticipantIdentity>,
): CalendarEvent {
    val leader = stored?.organizer
    val asking = askingOrganizer(identities)
    return when {
        isLedBy(sender) && (leader == null || stored.isLedBy(sender)) -> this
        asking != null && stored == null -> this
        asking != null && stored?.isLedBy(asking) == true -> CalendarEvent(JsonObject(stored.json + REQUESTED))
        leader != null -> CalendarEvent(JsonObject(stored.json + PUBLISHED))
        isCancellation -> CalendarEvent(json.withoutGuests())
        else -> CalendarEvent(JsonObject(json.withoutGuests() + PUBLISHED))
    }
}

/**
 * The organizer whose answer this file asks the user for; null when it asks for none. It has to be
 * named as the organizer's address, without which saving the event could invite its guests.
 */
private fun CalendarEvent.askingOrganizer(identities: List<ParticipantIdentity>): String? =
    organizer
        ?.bareAddress()
        ?.takeIf { it.isNotEmpty() && "organizerCalendarAddress" in json && isRequest }
        ?.takeIf { InvitationFile(this, stored = null, identities).asksForAnswer }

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
private val REQUESTED = "method" to JsonPrimitive("request")
private const val OVERRIDES = "recurrenceOverrides"
