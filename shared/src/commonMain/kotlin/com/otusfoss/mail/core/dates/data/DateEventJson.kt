package com.otusfoss.mail.core.dates.data

import com.otusfoss.core.jmap.SetMethod
import com.otusfoss.core.jmap.calendars.CalendarEvent
import com.otusfoss.core.jmap.calendars.CalendarEventType
import com.otusfoss.core.jmap.calendars.period
import com.otusfoss.mail.core.dates.domain.CalendarDate
import com.otusfoss.mail.core.dates.domain.CalendarEntry
import com.otusfoss.mail.core.dates.domain.DateSpan
import com.otusfoss.mail.core.relay.data.crypto.sha256
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atTime
import kotlinx.datetime.format.char
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlin.time.Duration.Companion.minutes

/**
 * The uid of a date's event, the same on every device and at every try, so saving twice makes one
 * event. A date of a calendar file takes the file's, which the invite card saves under. A booking
 * is one event whichever of its sender's mails names it; any other date belongs to its mail. A
 * booking number that one mail gives two dates does not tell them apart, so their days do.
 * Everyone the calendar is shared with can read a uid, so it is a hash.
 */
internal fun CalendarDate.eventUid(accountId: String): String {
    date.uid?.let { return it }
    val booking = date.booking
    val day = (date.found ?: date.day).toString()
    val names =
        if (booking != null && sender != null) {
            listOfNotNull("booking", accountId, sender, booking, day.takeIf { sharesBooking })
        } else {
            listOf("mail", accountId, mail.emailId, date.kind.name, date.title.orEmpty(), day)
        }
    // As JSON, so that no two lists of names read the same.
    return sha256(JsonArray(names.map(::JsonPrimitive)).toString().encodeToByteArray()).toHexString()
}

/**
 * The `CalendarEvent/set` that writes [entry]: a new event of [uid], or the new title, time, and
 * calendar of the [stored] one, whose other settings stay. A [free] event blocks no time.
 */
internal fun CalendarEntry.saving(
    accountId: String,
    uid: String,
    stored: String?,
    free: Boolean,
): SetMethod {
    val target = JsonObject(mapOf(calendarId to JsonPrimitive(true)))
    val written = mapOf("title" to JsonPrimitive(title), "calendarIds" to target) + span.written()
    if (stored != null) return updating(accountId, stored, written)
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
): SetMethod = updating(accountId, id, span.written() - "duration")

internal fun removing(
    accountId: String,
    id: String,
): SetMethod = SetMethod(CalendarEventType, accountId, destroy = listOf(id), extra = QUIET)

/** Whether this event starts when [span] does, both as whole days or both at a time. */
internal fun CalendarEvent.startsAs(span: DateSpan): Boolean =
    when (span) {
        // A whole day is the same day in every zone.
        is DateSpan.Days -> allDay && period(TimeZone.UTC)?.start?.date == span.firstDay

        is DateSpan.Timed -> !allDay && period(span.zone)?.start == span.start
    }

private fun updating(
    accountId: String,
    id: String,
    properties: Map<String, JsonElement>,
): SetMethod = SetMethod(CalendarEventType, accountId, update = mapOf(id to JsonObject(properties)), extra = QUIET)

/** The properties that say when an event is. A null one takes the stored value away. */
private fun DateSpan.written(): Map<String, JsonElement> =
    when (this) {
        is DateSpan.Timed -> {
            times(start, JsonPrimitive(zone.id), allDay = false, duration = minutes.minutes.toIsoString())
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

private const val CREATION = "date"
