package com.otusfoss.mail.testing

import com.otusfoss.core.jmap.JmapCapability
import com.otusfoss.core.jmap.JmapConnections
import kotlinx.io.IOException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/**
 * Ada's server, which reads the calendar [files] by their blob id. [requests] lists the blobs each
 * request asked for. Without [parses] it has calendars and cannot read files.
 */
internal class ParseServer(
    val files: MutableMap<String, String>,
    parses: Boolean = true,
) {
    val requests = mutableListOf<List<String>>()

    /** The request and response bodies so far, without HTTP headers and the session. */
    var bytes = 0

    /** What happens while the server works on an answer. */
    var answering: () -> Unit = {}

    /** Whether the network is down. */
    var down = false

    /** The blobs the server answers the method with an error for. */
    var refused: Set<String> = emptySet()

    /** The blobs whose answer does not read. */
    var garbled: Set<String> = emptySet()

    /** A request that asks for one of these gets no answer. */
    var kills: Set<String> = emptySet()

    val connections: JmapConnections =
        adaConnections(if (parses) CALENDAR_SESSION else CALENDARS_ONLY_SESSION) { body ->
            if (down) throw IOException("The network is down")
            answering()
            answer(body).also { bytes += body.encodeToByteArray().size + it.encodeToByteArray().size }
        }

    private fun answer(body: String): String {
        val request = Json.parseToJsonElement(body).jsonObject
        val calls = request.getValue("methodCalls").jsonArray
        // The request that only asks whether the server answers.
        val (name, _, first) = calls.first().jsonArray
        if (name.jsonPrimitive.content == "Email/get") return noMail(first)
        // Stalwart takes the parse capability only beside the one it extends.
        val allowed = JsonPrimitive(JmapCapability.CALENDARS) in request.getValue("using").jsonArray
        val asked =
            calls.map { call ->
                val (_, arguments, id) = call.jsonArray
                (arguments as JsonObject)
                    .getValue("blobIds")
                    .jsonArray
                    .single()
                    .jsonPrimitive.content to id
            }
        requests += asked.map { it.first }
        if (asked.any { it.first in kills }) throw IOException("The server closed the connection")
        val responses =
            asked.map { (blob, id) ->
                when {
                    !allowed -> """["error", {"type": "unknownMethod"}, $id]"""
                    blob in refused -> """["error", {"type": "serverFail"}, $id]"""
                    blob in garbled -> """["CalendarEvent/parse", {"parsed": {"$blob": "no"}}, $id]"""
                    else -> """["CalendarEvent/parse", {"parsed": {"$blob": [${files.getValue(blob)}]}}, $id]"""
                }
            }
        return """{"methodResponses": [${responses.joinToString()}]}"""
    }
}

private fun noMail(call: JsonElement) =
    """{"methodResponses": [["Email/get", {"accountId": "d333333", "state": "e0", "list": []}, $call]]}"""

private val CALENDARS_ONLY_SESSION =
    CALENDAR_SESSION.replace(", \"urn:ietf:params:jmap:calendars:parse\": {}", "")
