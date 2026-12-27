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
    var ignoresHeaders = false
    var down = false

    fun connections(vararg others: JmapLogin): JmapConnections =
        adaConnections(SUBMISSION_SESSION, adaLogins(*others)) { body ->
            if (down) throw IOException("The network is down")
            var found = emptyList<JsonObject>()
            answerEach(body) { method, arguments, _ ->
                when (method) {
                    "Email/query" -> {
                        queries += arguments
                        val matching = matching(arguments.getValue("filter").jsonObject)
                        val position = arguments["position"]?.jsonPrimitive?.int ?: 0
                        found = matching.drop(position).take(arguments.getValue("limit").jsonPrimitive.int)
                        val ids = JsonArray(found.map { it.getValue("id") })
                        """{"accountId": "d333333", "ids": $ids, "position": $position}"""
                    }

                    "Email/get" -> {
                        val asked = arguments["ids"]?.jsonArray?.map { it.jsonPrimitive.content }
                        val list = asked?.let { ids -> all().filter { it.id in ids } } ?: found
                        """{"accountId": "d333333", "state": "e", "list": ${JsonArray(list)}, "notFound": []}"""
                    }

                    "Mailbox/get" -> {
                        MAILBOXES
                    }

                    else -> {
                        error("unexpected $method")
                    }
                }
            }
        }

    private fun all(): List<JsonObject> = emails.map { Json.parseToJsonElement(it).jsonObject }

    /** Every condition is under one AND; header conditions come as their own OR. */
    private fun matching(filter: JsonObject): List<JsonObject> {
        val conditions = filter["conditions"]?.jsonArray?.map { it.jsonObject } ?: listOf(filter)
        val after = conditions.firstNotNullOf { it["after"] }.jsonPrimitive.content
        val bins = conditions.firstNotNullOfOrNull { it["inMailboxOtherThan"] }?.jsonArray.orEmpty()
        val byHeader = "header" in filter.toString()
        if (byHeader && ignoresHeaders) return emptyList()
        return all()
            .filter { it.text("receivedAt") >= after }
            .filter { email ->
                email
                    .getValue("mailboxIds")
                    .jsonObject.keys
                    .any { box -> bins.none { it.text == box } }
            }.filter { !byHeader || LIST_HEADER in it }
            .sortedByDescending { it.text("receivedAt") }
    }

    private val JsonObject.id: String get() = text("id")
    private val JsonElement.text: String get() = jsonPrimitive.content

    private fun JsonObject.text(name: String): String = getValue(name).jsonPrimitive.content

    private companion object {
        const val LIST_HEADER = "header:List-Unsubscribe:asURLs"
        const val MAILBOXES = """{"accountId": "d333333", "state": "m", "notFound": [], "list": [
            {"id": "a", "name": "Inbox", "role": "inbox"}, {"id": "t", "name": "Trash", "role": "trash"}]}"""
    }
}
