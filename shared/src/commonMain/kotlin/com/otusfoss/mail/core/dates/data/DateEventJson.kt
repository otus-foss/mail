package com.otusfoss.mail.core.dates.data

import com.otusfoss.core.jmap.SetMethod
import com.otusfoss.core.jmap.calendars.CalendarEvent
import com.otusfoss.core.jmap.calendars.CalendarEventType
import com.otusfoss.core.jmap.calendars.period
import com.otusfoss.mail.core.calendars.data.repeats
import com.otusfoss.mail.core.dates.domain.CalendarEntry
import com.otusfoss.mail.core.dates.domain.DateSpan
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atTime
import kotlinx.datetime.format.char
import kotlinx.datetime.toInstant
import kotlinx.datetime.toLocalDateTime
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant

/**
 * The `CalendarEvent/set` that writes [entry]: a new event of [uid], or the new title, time, and
 * calendar of the [stored] one, whose other settings stay. A [free] event blocks no time.
 */
internal fun CalendarEntry.saving(
    accountId: String,
    uid: String,
    stored: String?,
    free: Boolean,
    ifInState: String,
): SetMethod {
    val target = JsonObject(mapOf(calendarId to JsonPrimitive(true)))
    val written = mapOf("title" to JsonPrimitive(title), "calendarIds" to target) + span.written()
    if (stored != null) return updating(accountId, stored, written, ifInState)
    val event =
        buildMap {
            put("@type", JsonPrimitive("Event"))
            put("uid", JsonPrimitive(uid))
            putAll(written.filterValues { it != JsonNull })
            if (free) put("freeBusyStatus", JsonPrimitive("free"))
        }
    return SetMethod(CalendarEventType, accountId, create = mapOf(CREATION to JsonObject(event)), extra = QUIET)
}

/** The `CalendarEvent/set` that puts the event [id] where [span] is, and keeps how long it lasts. */
internal fun moving(
    accountId: String,
    id: String,
    span: DateSpan,
    ifInState: String,
): SetMethod = updating(accountId, id, span.written() - "duration", ifInState)

internal fun removing(
    accountId: String,
    id: String,
    ifInState: String,
): SetMethod = SetMethod(CalendarEventType, accountId, destroy = listOf(id), ifInState = ifInState, extra = QUIET)

/**
 * Whether this event is still the app's to change: nobody else is in it, and it does not repeat.
 * The app makes neither kind, so the user did.
 */
internal val CalendarEvent.isOurs: Boolean
    get() = participants.isEmpty() && !repeats

/** Whether this event starts when [span] does, both as whole days or both at a time. */
internal fun CalendarEvent.startsAs(span: DateSpan): Boolean =
    when (span) {
        // A whole day is the same day in every zone.
        is DateSpan.Days -> allDay && period(TimeZone.UTC)?.start?.date == span.firstDay

        is DateSpan.Timed -> !allDay && startsAt(span.zone) == span.starts
    }

/**
 * The moment a timed event starts, one without a time zone on the clock of [zone]. Its local time in
 * another zone would not tell the two of an hour apart that the clocks pass twice.
 */
private fun CalendarEvent.startsAt(zone: TimeZone): Instant? {
    val clock = if (timeZone == null) zone else UTC
    return period(clock)?.start?.toInstant(clock)
}

private fun updating(
    accountId: String,
    id: String,
    properties: Map<String, JsonElement>,
    ifInState: String,
): SetMethod {
    val patch = mapOf(id to JsonObject(properties))
    return SetMethod(CalendarEventType, accountId, update = patch, ifInState = ifInState, extra = QUIET)
}

/** The properties that say when an event is. A null one takes the stored value away. */
private fun DateSpan.written(): Map<String, JsonElement> =
    when (this) {
        is DateSpan.Timed -> {
            // The clock of the zone names the first of an hour that comes twice, so the second is written in UTC.
            val clock = zone.takeIf { start.toInstant(it) == starts } ?: UTC
            times(
                starts.toLocalDateTime(clock),
                JsonPrimitive(clock.id),
                allDay = false,
                duration = minutes.minutes.toIsoString(),
            )
        }

        is DateSpan.Days -> {
            times(firstDay.atTime(0, 0), JsonNull, allDay = true, duration = "P${days}D")
        }
    }

private fun times(
    start: LocalDateTime,
    zone: JsonElement,
    allDay: Boolean,
    duration: String,
): Map<String, JsonElement> =
    mapOf(
        "start" to JsonPrimitive(JSCALENDAR.format(start)),
        "timeZone" to zone,
        "showWithoutTime" to JsonPrimitive(allDay),
        "duration" to JsonPrimitive(duration),
    )

/** JSCalendar's LocalDateTime, which always has seconds. */
private val JSCALENDAR =
    LocalDateTime.Format {
        year()
        char('-')
        monthNumber()
        char('-')
        day()
        char('T')
        hour()
        char(':')
        minute()
        char(':')
        second()
    }

/** Nobody else takes part, and no server is to write to anybody. */
private val QUIET = mapOf("sendSchedulingMessages" to JsonPrimitive(false))

internal const val CREATION = "date"

/** UTC by its name in the time zone database, which is what JSCalendar takes. */
private val UTC = TimeZone.of("Etc/UTC")
