package com.otusfoss.mail.feature.read.data

import com.otusfoss.core.jmap.JmapFilter
import com.otusfoss.core.jmap.calendars.CalendarEvent
import com.otusfoss.mail.core.calendars.data.events
import com.otusfoss.mail.core.calendars.data.uidIs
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

/** The user's copy of [parsed], which for one occurrence of a series is that occurrence. */
internal suspend fun MailAccount.storedCopy(
    parsed: CalendarEvent,
    zone: TimeZone,
): CalendarEvent? {
    val uid = uidIs(parsed.uid.orEmpty())
    val occurrence = parsed.recurrenceId
    return if (occurrence == null) {
        matching(JmapFilter.Condition(uid)).firstOrNull { it.recurrenceId == null }
    } else {
        occurrence(uid, occurrence, zone)
    }
}

/** Every event of [day], each occurrence of a series on its own. */
internal suspend fun MailAccount.eventsOn(
    day: LocalDate,
    zone: TimeZone,
): List<CalendarEvent> = events(JsonObject(emptyMap()), day, day.plus(1, DateTimeUnit.DAY), zone)

/** The occurrence may have been moved before, so its neighborhood is searched, not its day. */
private suspend fun MailAccount.occurrence(
    uid: JsonObject,
    recurrenceId: String,
    zone: TimeZone,
): CalendarEvent? {
    val original = LocalDateTime.Formats.ISO.parseOrNull(recurrenceId) ?: return null
    val from = original.date.minus(1, DateTimeUnit.MONTH)
    val until = original.date.plus(1, DateTimeUnit.MONTH)
    return events(uid, from, until, zone).firstOrNull { it.recurrenceId == recurrenceId }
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
