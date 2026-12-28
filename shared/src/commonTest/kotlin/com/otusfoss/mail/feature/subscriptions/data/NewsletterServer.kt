package com.otusfoss.mail.feature.subscriptions.data

import com.otusfoss.core.jmap.JmapConnections
import com.otusfoss.core.jmap.login.JmapLogin
import com.otusfoss.mail.testing.SUBMISSION_SESSION
import com.otusfoss.mail.testing.adaConnections
import com.otusfoss.mail.testing.adaLogins
import com.otusfoss.mail.testing.answerEach
import kotlinx.io.IOException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/** A mail server whose `Email/query` knows the conditions the newsletter scan sends. */
internal class NewsletterServer {
    val emails = mutableListOf<String>()
    val queries = mutableListOf<JsonObject>()

    /** The ids of the emails read in full, so not those asked only for their date. */
    val read = mutableListOf<String>()
    var requests = 0
    var ignoresHeaders = false
    var down = false

    /** The request after which the network is down; null for never. */
    var dropsAfter: Int? = null

    /** The most ids one `Email/query` gives, which it names (RFC 8620, section 5.5) unless it cuts [silently]. */
    var maxIds = Int.MAX_VALUE
    var silently = false

    /** Whether `Email/query` counts its results when asked to. */
    var counts = true

    /** The states `Email/changes` still knows, and the one the mail is in now. */
    val states = mutableSetOf("e")
    var state = "e"

    fun connections(vararg others: JmapLogin): JmapConnections =
        adaConnections(SUBMISSION_SESSION, adaLogins(*others)) { body ->
            if (down || dropsAfter?.let { requests >= it } == true) throw IOException("The network is down")
            requests++
            var found = emptyList<JsonObject>()
            answerEach(body) { method, arguments, _ ->
                when (method) {
                    "Email/query" -> query(arguments).also { found = it.second }.first
                    "Email/get" -> emails(arguments, found)
                    "Email/changes" -> changes(arguments.getValue("sinceState").text)
                    "Mailbox/get" -> MAILBOXES
                    else -> error("unexpected $method")
                }
            }.replace("""["Email/changes", $FORGOTTEN""", """["error", $FORGOTTEN""")
        }

    /** Moves the account on to its next `Email` state. */
    fun changed() {
        state = "e${states.size}"
        states += state
    }

    private fun query(arguments: JsonObject): Pair<String, List<JsonObject>> {
        queries += arguments
        val position = arguments["position"]?.jsonPrimitive?.int ?: 0
        val limit = arguments.getValue("limit").jsonPrimitive.int
        val matching = matching(arguments.getValue("filter").jsonObject)
        val found = matching.drop(position).take(minOf(limit, maxIds))
        val ids = JsonArray(found.map { it.getValue("id") })
        val cut = if (limit > maxIds && !silently) """, "limit": $maxIds""" else ""
        val total = if (counts && "calculateTotal" in arguments) """, "total": ${matching.size}""" else ""
        return """{"accountId": "d333333", "ids": $ids, "position": $position$cut$total}""" to found
    }

    private fun emails(
        arguments: JsonObject,
        found: List<JsonObject>,
    ): String {
        val asked = arguments["ids"]?.jsonArray?.map { it.text }?.toSet()
        val list = asked?.let { ids -> all().filter { it.id in ids } } ?: found
        if (arguments.getValue("properties").jsonArray.size > 2) read += list.map { it.id }
        return """{"accountId": "d333333", "state": "$state", "list": ${JsonArray(list)}, "notFound": []}"""
    }

    private fun changes(since: String): String {
        if (since !in states) return FORGOTTEN
        return """{"accountId": "d333333", "oldState": "$since", "newState": "$state",
            "hasMoreChanges": false, "created": [], "updated": [], "destroyed": []}"""
    }

    private fun all(): List<JsonObject> = emails.map { Json.parseToJsonElement(it).jsonObject }

    /** Every condition is under one AND; several header or `inMailbox` conditions come as their own OR. */
    private fun matching(filter: JsonObject): List<JsonObject> {
        val conditions = filter["conditions"]?.jsonArray?.map { it.jsonObject } ?: listOf(filter)
        val after = conditions.firstNotNullOf { it["after"] }.jsonPrimitive.content
        val bins = conditions.firstNotNullOfOrNull { it["inMailboxOtherThan"] }?.jsonArray.orEmpty()
        val inBoxes =
            conditions
                .flatMap { one -> one["conditions"]?.jsonArray?.map { it.jsonObject } ?: listOf(one) }
                .mapNotNull { it["inMailbox"] }
        val byHeader = "header" in filter.toString()
        if (byHeader && ignoresHeaders) return emptyList()
        return all()
            .filter { it.text("receivedAt") >= after }
            .filter { email ->
                email
                    .getValue("mailboxIds")
                    .jsonObject.keys
                    .any { box -> bins.none { it.text == box } }
            }.filter { email ->
                inBoxes.isEmpty() || inBoxes.any { it.text in email.getValue("mailboxIds").jsonObject }
            }.filter { !byHeader || LIST_HEADER in it }
            .sortedByDescending { it.text("receivedAt") }
    }

    private val JsonObject.id: String get() = text("id")
    private val JsonElement.text: String get() = jsonPrimitive.content

    private fun JsonObject.text(name: String): String = getValue(name).jsonPrimitive.content

    private companion object {
        const val FORGOTTEN = """{"type": "cannotCalculateChanges"}"""
        const val LIST_HEADER = "header:List-Unsubscribe:asURLs"
        const val MAILBOXES = """{"accountId": "d333333", "state": "m", "notFound": [], "list": [
            {"id": "a", "name": "Inbox", "role": "inbox"}, {"id": "t", "name": "Trash", "role": "trash"}]}"""
    }
}

/** A mail in the folder [box], from no list without [leave], the way out of its list. */
internal fun newsletterMail(
    id: String,
    day: String,
    from: String = "news@shop.example.org",
    name: String = "Shop",
    leave: String? = "https://shop.example.org/u",
    post: Boolean = false,
    box: String = "a",
    verified: Boolean = false,
): String {
    val unsubscribe = leave?.let { """, "header:List-Unsubscribe:asURLs": ["$it"]""" }.orEmpty()
    val oneClick =
        if (post) """, "header:List-Unsubscribe-Post:asText": "List-Unsubscribe=One-Click"""" else ""
    val pass = "mail.example.org; dmarc=pass header.from=${from.substringAfter('@')}"
    val results = if (verified) """, "header:Authentication-Results:asRaw:all": ["$pass"]""" else ""
    return """{"id": "$id", "receivedAt": "${day}T08:00:00Z", "mailboxIds": {"$box": true},
        "from": [{"name": "$name", "email": "$from"}]$unsubscribe$oneClick$results}"""
}
