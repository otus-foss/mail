package com.otusfoss.mail.testing

import com.otusfoss.core.jmap.JmapConnections
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.io.IOException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/**
 * Ada's account with calendars, for a mail whose file [file] parses to the events in it. It knows
 * the calendars `home`, `work`, the default, and `team`, which she may only read, unless
 * [calendars] names others. It holds the [stored] events and whatever a `/set` makes of them. A
 * query filters by `uid` alone, so a test stores only the events of the day it looks at. The
 * first event it creates gets the id `new`, the next `new2`. Every call is recorded in [calls].
 * `Calendar/set` moves the default, unless it is in [refused], which it ignores without an error.
 */
internal class FakeCalendarServer(
    private val file: String = "",
    vararg stored: String,
    calendars: String = CALENDARS,
    dispatcher: CoroutineDispatcher? = null,
) {
    val calls = mutableListOf<Pair<String, JsonObject>>()

    /** Methods the server refuses. */
    var refused: Set<String> = emptySet()

    /** Whether the network is down. */
    var down = false

    private var calendarList = Json.parseToJsonElement("[$calendars]").jsonArray.map { it.jsonObject }

    /** The id of the default calendar, if there is one. */
    val defaultCalendar: String?
        get() =
            calendarList
                .firstOrNull { it["isDefault"] == JsonPrimitive(true) }
                ?.getValue("id")
                ?.jsonPrimitive
                ?.content

    /** The events the server holds now. */
    var events = stored.map { Json.parseToJsonElement(it).jsonObject }
        private set

    val connections: JmapConnections =
        adaConnections(CALENDAR_SESSION, dispatcher = dispatcher) { body ->
            if (down) throw IOException("The network is down")
            answerEach(body) { method, arguments, _ ->
                calls += method to arguments
                answer(method, arguments)
            }
        }

    /** The one `CalendarEvent/set` sent. */
    fun set(): JsonObject = sets().single()

    /** Every `CalendarEvent/set` sent, in order. */
    fun sets(): List<JsonObject> = calls.filter { it.first == "CalendarEvent/set" }.map { it.second }

    private fun answer(
        method: String,
        arguments: JsonObject,
    ): String =
        when (method) {
            "CalendarEvent/parse" -> """{"accountId": "d333333", "parsed": {"ics": [$file]}}"""
            "Calendar/get" -> """{"state": "c", "list": ${JsonArray(calendarList)}, "notFound": []}"""
            "Calendar/set" -> setDefault(arguments)
            "ParticipantIdentity/get" -> """{"state": "p", "list": [$IDENTITY], "notFound": []}"""
            "CalendarEvent/query" -> query(arguments)
            "CalendarEvent/get" -> """{"state": "e", "list": ${JsonArray(found)}, "notFound": []}"""
            "CalendarEvent/set" -> set(arguments)
            else -> error("unexpected method $method")
        }

    private fun setDefault(arguments: JsonObject): String {
        val id = arguments.getValue("onSuccessSetIsDefault")
        if ("Calendar/set" !in refused) {
            calendarList = calendarList.map { JsonObject(it + ("isDefault" to JsonPrimitive(it["id"] == id))) }
        }
        return """{"newState": "c2"}"""
    }

    // What the last query matched, which the /get in the same request refers to.
    private var found = emptyList<JsonObject>()

    private fun query(arguments: JsonObject): String {
        val filter = arguments.getValue("filter").jsonObject
        // One uid, or an OR of them.
        val conditions = filter["conditions"]?.jsonArray?.map { it.jsonObject } ?: listOf(filter)
        val uids = conditions.mapNotNull { it["uid"] }
        found = events.filter { uids.isEmpty() || it["uid"] in uids }
        return """{"queryState": "q", "ids": ${JsonArray(found.map { it.getValue("id") })}, "position": 0}"""
    }

    private fun set(arguments: JsonObject): String {
        val refusal = "CalendarEvent/set" in refused

        fun outcome(
            done: String,
            name: String,
            keys: Collection<String>,
            value: String,
        ): String {
            val error = """{"type": "forbidden"}"""
            val entries = keys.joinToString { "\"$it\": ${if (refusal) error else value}" }
            return """"${if (refusal) "not$name" else done}": {$entries}"""
        }
        if (!refusal) apply(arguments)
        val id = if (refusal) "new" else lastId
        val created = outcome("created", "Created", keys(arguments, "create"), """{"id": "$id"}""")
        val updated = outcome("updated", "Updated", keys(arguments, "update"), "null")
        val destroyed = arguments["destroy"]?.jsonArray?.map { it.jsonPrimitive.content }.orEmpty()
        val gone =
            if (refusal) {
                outcome("", "Destroyed", destroyed, "")
            } else {
                "\"destroyed\": ${JsonArray(destroyed.map(::JsonPrimitive))}"
            }
        return """{"newState": "n", $created, $updated, $gone}"""
    }

    private var made = 0
    private val lastId: String get() = if (made > 1) "new$made" else "new"

    /** Keeps what a `/set` did, so that a later query finds it. */
    private fun apply(arguments: JsonObject) {
        val destroyed = arguments["destroy"]?.jsonArray.orEmpty()
        val updates = arguments["update"]?.jsonObject.orEmpty()
        val created =
            arguments["create"]?.jsonObject?.values.orEmpty().map {
                made++
                JsonObject(it.jsonObject + ("id" to JsonPrimitive(lastId)))
            }
        events =
            events
                .filterNot { it["id"] in destroyed }
                .map { event ->
                    val patch = updates[event.getValue("id").jsonPrimitive.content]?.jsonObject
                    if (patch == null) event else JsonObject((event + patch).filterValues { it != JsonNull })
                } + created
    }

    private fun keys(
        arguments: JsonObject,
        name: String,
    ) = arguments[name]?.jsonObject?.keys.orEmpty()
}

internal val CALENDAR_SESSION =
    STALWART_SESSION.replace(
        "\"urn:ietf:params:jmap:mail\": {}}",
        "\"urn:ietf:params:jmap:mail\": {}, \"urn:ietf:params:jmap:calendars\": {}, " +
            "\"urn:ietf:params:jmap:calendars:parse\": {}}",
    )

private const val MAY_WRITE = """"isSubscribed": true, "myRights": {"mayReadItems": true, "mayWriteAll": true}"""
private const val CALENDARS = """
{"id": "home", "name": "Home", "sortOrder": 1, $MAY_WRITE},
{"id": "work", "name": "Work", "color": "#3d6fe3", "sortOrder": 2, "isDefault": true, $MAY_WRITE},
{"id": "team", "name": "Team", "sortOrder": 3, "isSubscribed": true, "myRights": {"mayReadItems": true}}
"""
private const val IDENTITY = """{"id": "me", "calendarAddress": "mailto:ada@example.org"}"""
