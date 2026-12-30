package com.otusfoss.mail.core.calendars.data

import com.otusfoss.core.jmap.GetMethod
import com.otusfoss.core.jmap.GetResult
import com.otusfoss.core.jmap.JmapCall
import com.otusfoss.core.jmap.JmapFilter
import com.otusfoss.core.jmap.JmapIds
import com.otusfoss.core.jmap.JmapRequestBuilder
import com.otusfoss.core.jmap.QueryMethod
import com.otusfoss.core.jmap.calendars.CalendarEvent
import com.otusfoss.core.jmap.calendars.CalendarEventType
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/** Asks for the events of [accountId] that match [filter], query and read in one request. */
internal fun JmapRequestBuilder.events(
    accountId: String,
    filter: JmapFilter,
    extra: Map<String, JsonElement> = emptyMap(),
): JmapCall<GetResult<CalendarEvent>> {
    val found = call(QueryMethod(CalendarEventType, accountId, filter, extra = extra))
    return call(GetMethod(CalendarEventType, accountId, JmapIds.Result(found.resultOf("/ids"))))
}

/** The filter condition that an event has the id [uid], which all its copies share. */
internal fun uidIs(uid: String): JsonObject = JsonObject(mapOf("uid" to JsonPrimitive(uid)))
