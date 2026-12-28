package com.otusfoss.mail.feature.read.data

import com.otusfoss.core.jmap.JmapFilter
import com.otusfoss.core.jmap.anyOf
import com.otusfoss.core.jmap.calendars.CalendarEvent
import com.otusfoss.core.jmap.calendars.isSameOccurrence
import com.otusfoss.mail.core.calendars.data.events
import com.otusfoss.mail.core.calendars.data.uidIs
import com.otusfoss.mail.core.dates.data.eventIn
import com.otusfoss.mail.core.dates.data.uids
import com.otusfoss.mail.core.dates.domain.CalendarDate
import com.otusfoss.mail.core.dates.domain.span
import com.otusfoss.mail.core.mail.MailAccount
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.minus
import kotlinx.datetime.plus
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

private const val LAST_YEAR = 9999

/** The user's copy of [parsed], which for one occurrence of a series is that occurrence. */
internal suspend fun MailAccount.storedCopy(
    parsed: CalendarEvent,
    zone: TimeZone,
): CalendarEvent? {
    val uid = uidIs(parsed.uid.orEmpty())
    return if (parsed.recurrenceId == null) {
        matching(JmapFilter.Condition(uid)).firstOrNull { it.recurrenceId == null }
    } else {
        occurrenceNear(uid, parsed, parsed.recurrenceId, zone)
            ?: occurrenceNear(uid, parsed, movedStart(uid, parsed), zone)
    }
}

/**
 * The event an earlier mail of one of these [bookings] added under the booking's own uid, which a
 * later mail's calendar file does not name.
 */
internal suspend fun MailAccount.bookedCopy(
    bookings: List<CalendarDate>,
    zone: TimeZone,
): CalendarEvent? =
    bookings.firstNotNullOfOrNull { date ->
        val uids = date.uids(id)
        val known = listOfNotNull(date.uid, uids.ofDay, uids.ofBooking).distinct()
        val held = matching(anyOf(known.map { JmapFilter.Condition(uidIs(it)) }))
        date.eventIn(held, uids, date.date.span(zone))
    }

/** Every event from the start of [first] to the end of [last], each occurrence of a series on its own. */
internal suspend fun MailAccount.eventsOn(
    first: LocalDate,
    last: LocalDate,
    zone: TimeZone,
): List<CalendarEvent> = events(JsonObject(emptyMap()), first, last.plus(1, DateTimeUnit.DAY), zone)

/** The occurrence may have been moved before, so the neighborhood of [start] is searched, not its day. */
private suspend fun MailAccount.occurrenceNear(
    uid: JsonObject,
    parsed: CalendarEvent,
    start: String?,
    zone: TimeZone,
): CalendarEvent? {
    // A date far past the year 9999 has no neighborhood: a month more is past what a date can hold.
    val day =
        LocalDateTime.Formats.ISO
            .parseOrNull(start.orEmpty())
            ?.date
            ?.takeIf { it.year <= LAST_YEAR } ?: return null
    val from = day.minus(1, DateTimeUnit.MONTH)
    val until = day.plus(1, DateTimeUnit.MONTH)
    return events(uid, from, until, zone).firstOrNull { it.isSameOccurrence(parsed) }
}

/** Where the series under [uid] moved the occurrence that [parsed] names, which can be months away. */
private suspend fun MailAccount.movedStart(
    uid: JsonObject,
    parsed: CalendarEvent,
): String? {
    val series = matching(JmapFilter.Condition(uid)).firstOrNull { it.recurrenceId == null }
    val changed = series?.json?.get("recurrenceOverrides") as? JsonObject ?: return null
    val patch =
        changed.entries
            .firstOrNull { (id, _) ->
                CalendarEvent(JsonObject(series.json + ("recurrenceId" to JsonPrimitive(id)))).isSameOccurrence(parsed)
            }?.value as? JsonObject
    return (patch?.get("start") as? JsonPrimitive)?.content
}

/** The events that match [filter] from the start of [from] to that of [until], each occurrence on its own. */
private suspend fun MailAccount.events(
    filter: JsonObject,
    from: LocalDate,
    until: LocalDate,
    zone: TimeZone,
): List<CalendarEvent> {
    val range = mapOf("after" to JsonPrimitive("${from}T00:00:00"), "before" to JsonPrimitive("${until}T00:00:00"))
    val expanded = mapOf("expandRecurrences" to JsonPrimitive(true), "timeZone" to JsonPrimitive(zone.id))
    return matching(JmapFilter.Condition(JsonObject(filter + range)), expanded)
}

private suspend fun MailAccount.matching(
    filter: JmapFilter,
    extra: Map<String, JsonElement> = emptyMap(),
): List<CalendarEvent> = connection.request { events(id, filter, extra) }.list
