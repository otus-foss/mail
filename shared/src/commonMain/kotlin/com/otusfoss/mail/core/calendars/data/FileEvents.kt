package com.otusfoss.mail.core.calendars.data

import com.otusfoss.core.jmap.calendars.CalendarEvent
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject

/*
 * What the events of a calendar file amount to, which the invite card and the dates in mail must
 * say alike.
 */

/**
 * The event of a file: the master of its one `uid`, else its first occurrence. Null for a file with
 * several events, or with none that has a `uid`.
 */
internal fun List<CalendarEvent>.singleEvent(): CalendarEvent? =
    takeIf { events -> events.mapNotNull { it.uid }.distinct().size == 1 }
        ?.let { events -> events.firstOrNull { it.recurrenceId == null } ?: events.first() }

/** Whether the file only tells of an event, so nobody is asked anything. */
internal val CalendarEvent.isPublished: Boolean get() = method == "publish"

internal val CalendarEvent.isCancelled: Boolean get() = status == "cancelled"

/** Whether the file calls an event off. */
internal val CalendarEvent.isCancellation: Boolean get() = method == "cancel"

/**
 * Whether anyone takes part besides the organizer, who then waits for answers. Someone without an
 * address is not the organizer.
 */
internal val CalendarEvent.hasGuests: Boolean
    get() =
        participants.values.any {
            "owner" !in it.roles && it.calendarAddress?.equals(organizer, ignoreCase = true) != true
        }

/** Whether it is a series, by a rule or by the occurrences it lists. */
internal val CalendarEvent.repeats: Boolean
    get() = REPEATS.any { json[it].holdsAny() }

/**
 * Whether this is an event to keep, such as a ticket's: once, standing, and without anyone to
 * answer. An invitation is not one, since whether it matters depends on the answer. The invite card
 * calls every such event one to add, never an invitation or a cancellation.
 */
internal val CalendarEvent.isToKeep: Boolean
    get() =
        (method == null || isPublished) &&
            !isCancelled &&
            status != "tentative" &&
            !repeats &&
            recurrenceId == null &&
            !hasGuests

/** An empty object or list says as little as a property that is not there. */
private fun JsonElement?.holdsAny(): Boolean =
    (this is JsonObject && isNotEmpty()) || (this is JsonArray && isNotEmpty())

/** The properties that make a series of an event, under the names of RFC 8984 and its successor. */
private val REPEATS = listOf("recurrenceRule", "recurrenceRules", "recurrenceOverrides")
