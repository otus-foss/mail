package com.otusfoss.mail.feature.read.data

import com.otusfoss.core.jmap.GetMethod
import com.otusfoss.core.jmap.JmapFilter
import com.otusfoss.core.jmap.JmapIds
import com.otusfoss.core.jmap.QueryMethod
import com.otusfoss.core.jmap.calendars.CalendarEvent
import com.otusfoss.core.jmap.calendars.CalendarEventType
import com.otusfoss.mail.core.mail.MailAccount
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.minus
import kotlinx.datetime.plus
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject

/** The user's copy of [parsed], which for one occurrence of a series is that occurrence. */
internal suspend fun MailAccount.storedCopy(
    parsed: CalendarEvent,
    zone: TimeZone,
): CalendarEvent? {
    val uid = buildJsonObject { put("uid", JsonPrimitive(parsed.uid)) }
    val occurrence = parsed.recurrenceId
    return if (occurrence == null) {
        events(QueryMethod(CalendarEventType, id, JmapFilter.Condition(uid))).firstOrNull { it.recurrenceId == null }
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
    val condition = JmapFilter.Condition(JsonObject(filter + range))
    return events(QueryMethod(CalendarEventType, id, condition, extra = expanded))
}

private suspend fun MailAccount.events(query: QueryMethod): List<CalendarEvent> =
    connection
        .request {
            val found = call(query)
            call(GetMethod(CalendarEventType, id, JmapIds.Result(found.resultOf("/ids"))))
        }.list
