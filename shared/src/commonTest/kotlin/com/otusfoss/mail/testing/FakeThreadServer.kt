package com.otusfoss.mail.testing

import com.otusfoss.core.jmap.JmapConnections
import kotlinx.io.IOException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/** One mail on a [FakeThreadServer]. */
internal data class ThreadedMail(
    val id: String,
    val thread: String,
    val from: String = "ada@example.org",
    val receivedAt: String = "2026-11-01T09:00:00Z",
    val answers: List<String> = emptyList(),
    val draft: Boolean = false,
    val automatic: Boolean = false,
) {
    fun toJson(): String =
        """{"id": "$id", "threadId": "$thread", "from": [{"email": "$from"}], "receivedAt": "$receivedAt",
            "keywords": ${if (draft) """{"${'$'}draft": true}""" else "{}"},
            "inReplyTo": [${answers.joinToString { "\"$it\"" }}],
            "header:Auto-Submitted:asText": ${if (automatic) "\"auto-replied\"" else "null"}}"""
}

/** What a [FakeThreadServer] takes in one request, call, and search. */
internal data class ThreadLimits(
    val objects: Int = 500,
    val calls: Int = 16,
    val found: Int = 5000,
)

/**
 * A server of Ada's [mails] that answers `Email/get`, `Thread/get`, and searches by header, resolves
 * back-references, and keeps to its [limits]. [refuse] names the error a call of the request with
 * that number, from 1, fails with, and [dropped] the requests whose connection breaks.
 */
internal class FakeThreadServer(
    val mails: List<ThreadedMail>,
    private val limits: ThreadLimits = ThreadLimits(),
    private val dropped: (Int) -> Boolean = { false },
    private val refuse: (request: Int, method: String) -> String? = { _, _ -> null },
) {
    var requests = 0
        private set

    val connections: JmapConnections =
        adaConnections(
            STALWART_SESSION.replace(
                "\"urn:ietf:params:jmap:core\": {}",
                "\"urn:ietf:params:jmap:core\": " +
                    """{"maxObjectsInGet": ${limits.objects}, "maxCallsInRequest": ${limits.calls}}""",
            ),
        ) { body ->
            requests++
            if (dropped(requests)) throw IOException("The connection broke")
            answer(body)
        }

    private fun answer(body: String): String {
        check(callsIn(body).size <= limits.calls) { "Too many calls: ${callsIn(body).map { it.name }}" }
        val results = mutableMapOf<String, JsonObject>()
        return JsonObject(
            mapOf(
                "methodResponses" to
                    JsonArray(
                        callsWithIds(body).map { (call, id) ->
                            val result = refuse(requests, call.name)?.let(::error) ?: result(call, results)
                            if ("type" !in result) results[id] = result
                            val name = if ("type" in result) "error" else call.name
                            JsonArray(listOf(JsonPrimitive(name), result, JsonPrimitive(id)))
                        },
                    ),
            ),
        ).toString()
    }

    private fun result(
        call: MethodCall,
        results: Map<String, JsonObject>,
    ): JsonObject {
        if (call.name == "Email/query") return search(call.arguments.getValue("filter"))
        val ids = call.arguments.ids(results)?.distinct() ?: return error("invalidResultReference")
        return when {
            ids.size > limits.objects -> error("requestTooLarge")
            call.name == "Email/get" -> list(ids.mapNotNull { id -> mails.firstOrNull { it.id == id }?.toJson() })
            call.name == "Thread/get" -> list(ids.map(::thread))
            else -> error("unknownMethod")
        }
    }

    private fun thread(id: String): String {
        val members = mails.filter { it.thread == id }.sortedBy { it.receivedAt }
        return """{"id": "$id", "emailIds": [${members.joinToString { "\"${it.id}\"" }}]}"""
    }

    /** The newest mails with a header that contains one of the searched texts. */
    private fun search(filter: JsonElement): JsonObject {
        val texts = filter.headerTexts().toSet()
        val found =
            mails
                .filter { mail -> mail.answers.any { answer -> texts.any { it in answer } } }
                .sortedByDescending { it.receivedAt }
                .take(limits.found)
        val ids = found.joinToString { "\"${it.id}\"" }
        return json("""{"queryState": "q", "ids": [$ids], "position": 0, "limit": ${limits.found}}""")
    }
}

private fun callsWithIds(body: String): List<Pair<MethodCall, String>> =
    callsIn(body).zip(
        json(body).getValue("methodCalls").jsonArray.map { it.jsonArray[2].jsonPrimitive.content },
    )

/** The ids a `/get` names, or those of an earlier result; null when that call failed. */
private fun JsonObject.ids(results: Map<String, JsonObject>): List<String>? {
    get("ids")?.let { return it.jsonArray.map { id -> id.jsonPrimitive.content } }
    val reference = path("#ids")
    val source = results[reference.getValue("resultOf").jsonPrimitive.content] ?: return null
    val path = reference.getValue("path").jsonPrimitive.content
    if (path == "/ids") return source.getValue("ids").jsonArray.map { it.jsonPrimitive.content }
    return source.getValue("list").jsonArray.map { it.jsonObject.getValue(path.substringAfterLast('/')) }.flatMap {
        if (it is JsonArray) it.map { id -> id.jsonPrimitive.content } else listOf(it.jsonPrimitive.content)
    }
}

/** The second part of each `header` condition in a filter. */
private fun JsonElement.headerTexts(): List<String> {
    val filter = jsonObject
    filter["header"]?.let { return listOfNotNull(it.jsonArray[1].jsonPrimitive.contentOrNull) }
    return filter.getValue("conditions").jsonArray.flatMap { it.headerTexts() }
}

private fun list(objects: List<String>) = json("""{"state": "s", "list": [${objects.joinToString()}]}""")

private fun error(type: String) = buildJsonObject { put("type", JsonPrimitive(type)) }

private fun json(text: String): JsonObject =
    Json
        .parseToJsonElement(text)
        .jsonObject
