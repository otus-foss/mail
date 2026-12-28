package com.otusfoss.mail.feature.contacts.data

import com.otusfoss.core.jmap.JmapClient
import com.otusfoss.core.jmap.JmapConnections
import com.otusfoss.core.jmap.login.LoginStore
import com.otusfoss.mail.testing.CONTACTS_ONLY_SESSION
import com.otusfoss.mail.testing.ids
import com.otusfoss.mail.testing.resolved
import com.otusfoss.mail.testing.stalwartLike
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.awaitCancellation
import kotlinx.io.IOException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray

/**
 * A contacts account in memory that other devices change with [put] and [destroy]. It searches cards by
 * address, counts them, and says what changed. The switches make it fail or refuse as real servers do.
 */
internal class FakeCardSearch(
    private val session: String = CONTACTS_ONLY_SESSION,
) {
    private var cards = emptyMap<String, JsonObject>()
    private val log = mutableListOf<String>()

    /** The methods of each request so far. */
    val requests = mutableListOf<List<String>>()
    val searches get() = requests.count { FILTERED in it }

    var forgotStates = false
    var countsCards = true
    var down = false
    var hangs = false

    /** Answers this many more requests, and then none. */
    var answersLeft = Int.MAX_VALUE

    /** Cards the server leaves out of a full read, so a device's copy misses them. */
    var skipped = emptySet<String>()

    fun put(
        id: String,
        email: String,
        photo: String? = null,
    ) {
        cards = cards + (id to card(id, email, photo))
        log += id
    }

    fun destroy(id: String) {
        cards = cards - id
        log += id
    }

    fun connections(
        store: LoginStore,
        dispatcher: CoroutineDispatcher,
    ) = JmapConnections(JmapClient(stalwartLike(session, emptyMap(), ::answer, dispatcher)), store, dispatcher)

    private suspend fun answer(body: String): String {
        if (hangs) awaitCancellation()
        if (down || answersLeft-- <= 0) throw IOException("The network is down")
        val results = mutableMapOf<String, JsonObject>()
        val names = mutableListOf<String>()
        val responses =
            Json.parseToJsonElement(body).jsonObject.getValue("methodCalls").jsonArray.map { call ->
                val (name, arguments, id) = call.jsonArray
                val method = name.jsonPrimitive.content
                names += if ("filter" in arguments.jsonObject) FILTERED else method
                val result = resolved(arguments.jsonObject, results)?.let { respond(method, it) }
                if (result != null) results[id.jsonPrimitive.content] = result
                JsonArray(listOf(JsonPrimitive(if (result == null) "error" else method), result ?: REFUSAL, id))
            }
        requests += names
        return buildJsonObject { put("methodResponses", JsonArray(responses)) }.toString()
    }

    private fun respond(
        method: String,
        arguments: JsonObject,
    ): JsonObject? =
        when (method) {
            "AddressBook/get" -> list(listOf(BOOK))
            "AddressBook/changes" -> changes(arguments, emptyList())
            "ContactCard/query" -> query(arguments)
            "ContactCard/get" -> list(arguments.ids()?.mapNotNull { cards[it] } ?: cards.values.toList())
            "ContactCard/changes" -> changes(arguments, log.drop(arguments.text("sinceState").toInt()))
            else -> null
        }

    private fun query(arguments: JsonObject): JsonObject {
        val email = arguments["filter"]?.email()
        val found =
            cards.keys
                .filter { email == null || cards.getValue(it).address().equals(email, ignoreCase = true) }
                .filter { email != null || "calculateTotal" in arguments || it !in skipped }
        val position = arguments["position"]?.jsonPrimitive?.int ?: 0
        val limit = arguments["limit"]?.jsonPrimitive?.int ?: Int.MAX_VALUE
        return buildJsonObject {
            put("ids", JsonArray(found.drop(position).take(limit).map(::JsonPrimitive)))
            put("position", position)
            put("queryState", "${log.size}")
            if (countsCards && "calculateTotal" in arguments) put("total", found.size)
        }
    }

    private fun changes(
        arguments: JsonObject,
        changed: List<String>,
    ): JsonObject? {
        if (forgotStates) return null
        val (left, gone) = changed.distinct().partition { it in cards }
        return buildJsonObject {
            put("oldState", arguments.getValue("sinceState"))
            put("newState", "${log.size}")
            put("hasMoreChanges", false)
            putJsonArray("created") {}
            put("updated", JsonArray(left.map(::JsonPrimitive)))
            put("destroyed", JsonArray(gone.map(::JsonPrimitive)))
        }
    }

    private fun list(found: List<JsonObject>) =
        buildJsonObject {
            put("state", "${log.size}")
            put("list", JsonArray(found))
            putJsonArray("notFound") {}
        }

    private companion object {
        const val FILTERED = "ContactCard/query by address"
        val REFUSAL = buildJsonObject { put("type", "cannotCalculateChanges") }
        val BOOK =
            Json
                .parseToJsonElement(
                    """{"id": "b1", "name": "Personal", "isDefault": true,
                    "myRights": {"mayRead": true, "mayWrite": true}}""",
                ).jsonObject

        fun card(
            id: String,
            email: String,
            photo: String?,
        ): JsonObject {
            val media =
                photo
                    ?.let { """, "media": {"p": {"kind": "photo", "uri": "data:image/png;base64,$it"}}""" }
                    .orEmpty()
            return Json
                .parseToJsonElement(
                    """{"id": "$id", "addressBookIds": {"b1": true}, "emails": {"e": {"address": "$email"}}$media}""",
                ).jsonObject
        }
    }
}

private fun JsonObject.text(key: String) = getValue(key).jsonPrimitive.content

private fun JsonObject.address() =
    getValue("emails")
        .jsonObject
        .getValue("e")
        .jsonObject
        .text("address")

/** The address a card filter asks for, inside any `AND`. */
private fun JsonElement.email(): String? =
    when (this) {
        is JsonObject -> this["email"]?.jsonPrimitive?.content ?: values.firstNotNullOfOrNull { it.email() }
        is JsonArray -> firstNotNullOfOrNull { it.email() }
        else -> null
    }
