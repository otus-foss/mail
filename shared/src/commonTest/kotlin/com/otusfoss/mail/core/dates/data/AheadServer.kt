package com.otusfoss.mail.core.dates.data

import com.otusfoss.core.jmap.JmapJson
import com.otusfoss.mail.core.mail.EmailObject
import com.otusfoss.mail.testing.MethodCall
import com.otusfoss.mail.testing.STALWART_SESSION
import com.otusfoss.mail.testing.callsIn
import com.otusfoss.mail.testing.fileEvent
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.content.TextContent
import io.ktor.http.headersOf
import kotlinx.io.IOException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.time.Instant

/** The Inbox, a folder of the user's own, Junk, Trash and Sent. */
private val FOLDERS =
    listOf("a" to "inbox", "u" to null, "j" to "junk", "t" to "trash", "s" to "sent").joinToString { (id, role) ->
        """{"id": "$id", "name": "folder-$id"${role?.let { """, "role": "$it"""" }.orEmpty()}}"""
    }

/**
 * A mail server that keeps what [add] gave it and answers the calls reading ahead makes, following
 * an `Email` state that counts the mails ever added. It notes every request and its size.
 */
internal class AheadServer {
    private val mails = mutableMapOf<String, JsonObject>()
    private val created = mutableListOf<String>()

    /** The method calls of each request answered. */
    val requests = mutableListOf<List<MethodCall>>()

    /** The bytes of the requests and their answers, without the session. */
    var bytes = 0L

    /** Hosts no request reaches. */
    val down = mutableSetOf<String>()

    /** Runs as each request comes in, before the host is looked at. */
    var reaching: suspend (host: String) -> Unit = {}

    /** A request that reads one of these mails gets an answer that does not read. */
    val broken = mutableSetOf<String>()

    /** A request that reads one of these mails gets `serverFail`. */
    val failing = mutableSetOf<String>()

    /** States from before this many mails can no longer be followed from. */
    var forgotten = 0

    /** What the server offers; calendar files are read only with a calendar session. */
    var session = STALWART_SESSION

    /** Every calendar file gets `serverFail`. */
    var refusesFiles = false

    /** The most ids one query answers with. */
    var queryCap = Int.MAX_VALUE

    /** The HTTP status a request gets; anything but OK is answered with nothing else. */
    var status: (List<MethodCall>) -> HttpStatusCode = { HttpStatusCode.OK }

    /** Runs before each request is answered. */
    var before: suspend (List<MethodCall>) -> Unit = {}

    val engine =
        MockEngine { request ->
            reaching(request.url.host)
            if (request.url.host in down) throw IOException("No route to ${request.url.host}")
            when (request.url.encodedPath) {
                "/.well-known/jmap" -> {
                    respond("", HttpStatusCode.TemporaryRedirect, headersOf(HttpHeaders.Location, "/jmap/session"))
                }

                "/jmap/session" -> {
                    respond(session, HttpStatusCode.OK, JSON)
                }

                else -> {
                    val body = (request.body as TextContent).text
                    val code = status(callsIn(body))
                    if (code == HttpStatusCode.OK) respond(answer(body), code, JSON) else respond("", code)
                }
            }
        }

    fun add(vararg added: EmailObject) = added.forEach { add(it) }

    fun add(mail: EmailObject) {
        mails[mail.id] = JmapJson.encodeToJsonElement(EmailObject.serializer(), mail).jsonObject
        created += mail.id
    }

    fun delete(id: String) {
        mails.remove(id)
    }

    /** The ids whose envelopes were asked for, once for each time. */
    fun envelopeAsks(): List<String> = asked(bodies = false)

    /** The ids whose bodies were asked for, once for each time. */
    fun bodyAsks(): List<String> = asked(bodies = true)

    private fun asked(bodies: Boolean): List<String> =
        requests
            .flatten()
            .filter { it.name == "Email/get" && ("fetchTextBodyValues" in it.arguments) == bodies }
            .flatMap { it.ids() }

    private suspend fun answer(body: String): String {
        val calls = callsIn(body)
        before(calls)
        requests += calls
        val read = calls.filter { it.name == "Email/get" }.flatMap { it.ids() }
        val answer = if (read.any { it in broken }) "not JSON" else replies(body, read.any { it in failing })
        bytes += body.encodeToByteArray().size + answer.encodeToByteArray().size
        return answer
    }

    private fun replies(
        body: String,
        fail: Boolean,
    ): String {
        val responses =
            Json.parseToJsonElement(body).jsonObject.getValue("methodCalls").jsonArray.map { call ->
                val (name, arguments, id) = call.jsonArray
                val method = name.jsonPrimitive.content
                val (answered, result) =
                    if ((fail && method == "Email/get") || (refusesFiles && method == "CalendarEvent/parse")) {
                        "error" to """{"type": "serverFail"}"""
                    } else {
                        reply(method, arguments.jsonObject)
                    }
                """["$answered", $result, $id]"""
            }
        return """{"methodResponses": [${responses.joinToString()}]}"""
    }

    private fun reply(
        method: String,
        arguments: JsonObject,
    ): Pair<String, String> =
        when (method) {
            "Mailbox/get" -> method to """{"accountId": "d333333", "state": "m1", "list": [$FOLDERS], "notFound": []}"""
            "Email/get" -> method to get(arguments)
            "Email/query" -> method to query(arguments)
            "Email/changes" -> changes(arguments)
            "CalendarEvent/parse" -> method to parse(arguments)
            else -> "error" to """{"type": "unknownMethod"}"""
        }

    private fun get(arguments: JsonObject): String {
        val properties = arguments.getValue("properties").jsonArray.map { it.jsonPrimitive.content } + "id"
        val found =
            MethodCall("Email/get", arguments)
                .ids()
                .mapNotNull { mails[it] }
                .map { mail -> JsonObject(mail.filterKeys { it in properties }) }
        return """{"accountId": "d333333", "state": "e${created.size}", "list": ${JsonArray(found)}, "notFound": []}"""
    }

    private fun query(arguments: JsonObject): String {
        val filter = arguments.getValue("filter").jsonObject
        val after = Instant.parse(filter.getValue("after").jsonPrimitive.content)
        val quiet = filter["inMailboxOtherThan"]?.jsonArray?.map { it.jsonPrimitive.content }.orEmpty()
        val matching =
            mails.values
                .filter {
                    it.received() >= after &&
                        it.getValue("mailboxIds").jsonObject.keys.any { id ->
                            id !in quiet
                        }
                }.sortedByDescending { it.received() }
        val position = arguments.getValue("position").jsonPrimitive.int
        val asked = arguments.getValue("limit").jsonPrimitive.int
        val ids = matching.drop(position).take(minOf(asked, queryCap)).map { it.getValue("id") }
        val limit = if (queryCap < asked) """, "limit": $queryCap""" else ""
        return """{"accountId": "d333333", "queryState": "q", "position": $position, "ids": ${JsonArray(ids)}$limit}"""
    }

    /** One event for the one file asked about. */
    private fun parse(arguments: JsonObject): String {
        val blob =
            arguments
                .getValue("blobIds")
                .jsonArray
                .single()
                .jsonPrimitive.content
        return """{"accountId": "d333333", "parsed": {"$blob": [${fileEvent("t-$blob")}]}}"""
    }

    private fun changes(arguments: JsonObject): Pair<String, String> {
        val since = arguments.getValue("sinceState").jsonPrimitive.content
        val from = since.drop(1).toInt()
        if (from < forgotten) return "error" to """{"type": "cannotCalculateChanges"}"""
        val page = created.drop(from).take(arguments.getValue("maxChanges").jsonPrimitive.int)
        val next = from + page.size
        return "Email/changes" to
            """{"accountId": "d333333", "oldState": "$since", "newState": "e$next",
                "hasMoreChanges": ${next < created.size}, "created": ${JsonArray(page.map(::JsonPrimitive))}}"""
    }

    private fun JsonObject.received(): Instant = Instant.parse(getValue("receivedAt").jsonPrimitive.content)

    private companion object {
        val JSON = headersOf(HttpHeaders.ContentType, "application/json")
    }
}

/** A status that fails each request [hits] names, and the four after it, as a server that restarts does. */
internal fun takenDownBy(hits: (List<MethodCall>) -> Boolean): (List<MethodCall>) -> HttpStatusCode {
    var failing = 0
    return { calls ->
        if (hits(calls)) failing = 5
        if (failing-- > 0) HttpStatusCode.ServiceUnavailable else HttpStatusCode.OK
    }
}

/** Whether one of these calls reads the body of a mail, or of [id] when one is named. */
internal fun List<MethodCall>.readsBodies(id: String? = null): Boolean =
    any { "fetchTextBodyValues" in it.arguments && (id == null || id in it.ids()) }

private fun MethodCall.ids(): List<String> =
    (arguments["ids"] as? JsonArray)
        ?.map {
            it.jsonPrimitive.content
        }.orEmpty()
