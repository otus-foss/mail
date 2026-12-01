package com.otusfoss.mail.core.remoteimages.data

import com.otusfoss.mail.testing.answerEach
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonPrimitive

/**
 * Ada's mail server for the relay route's tests: an inbox `i`, Spam `j`, and Trash `t`. Mail added
 * with [deliver] shows as created in the next `Email/changes`. [during] runs inside each answer, as
 * a removal racing a run would.
 */
internal class PrefetchServer {
    private val mail = mutableMapOf<String, TestMail>()
    private var created = emptyList<String>()
    private var state = 1
    val methods = mutableListOf<String>()
    var during: () -> Unit = {}

    fun deliver(vararg added: TestMail) {
        added.forEach { mail[it.id] = it }
        created = created + added.map { it.id }
    }

    fun answer(body: String): String {
        during()
        return answerEach(body) { method, arguments, _ ->
            methods += method
            when (method) {
                "Email/changes" -> changes()
                "Mailbox/get" -> MAILBOXES
                "Email/get" -> emails(arguments)
                else -> error("unexpected $method")
            }
        }
    }

    private fun changes(): String {
        val answer =
            """{"oldState": "e$state", "newState": "e${state + 1}", "hasMoreChanges": false,
               "created": [${created.joinToString { "\"$it\"" }}], "updated": [], "destroyed": []}"""
        state++
        created = emptyList()
        return answer
    }

    private fun emails(arguments: JsonObject): String {
        val ids = arguments.getValue("ids").jsonArray.map { it.jsonPrimitive.content }
        val bodies = arguments["properties"]?.jsonArray?.any { it.jsonPrimitive.content == "htmlBody" } == true
        val list = ids.mapNotNull { mail[it] }.map { if (bodies) it.bodyJson() else it.json() }
        return """{"state": "e$state", "list": [${list.joinToString()}], "notFound": []}"""
    }

    private companion object {
        const val MAILBOXES =
            """{"state": "b1", "list": [{"id": "i", "name": "Inbox", "role": "inbox"},
               {"id": "j", "name": "Junk", "role": "junk"}, {"id": "t", "name": "Trash", "role": "trash"}]}"""
    }
}

/**
 * One message for [PrefetchServer]: from [sender], in [mailbox], received at [received], with
 * `$seen` when [read], an `Authentication-Results` DMARC pass when [verified], and [images].
 */
internal data class TestMail(
    val id: String,
    val images: List<String> = listOf("https://img.example.com/$id.png"),
    val sender: String = "news@shop.example",
    val mailbox: String = "i",
    val received: String = "2026-11-01T10:05:00Z",
    val read: Boolean = false,
    val verified: Boolean = false,
) {
    fun json(): String {
        val keywords = if (read) """{"${'$'}seen": true}""" else "{}"
        val domain = sender.substringAfter('@')
        val results = if (verified) """["mx.example.org; dmarc=pass header.from=$domain"]""" else "[]"
        return """{"id": "$id", "mailboxIds": {"$mailbox": true}, "keywords": $keywords,
                   "from": [{"email": "$sender"}], "receivedAt": "$received",
                   "header:Authentication-Results:asRaw:all": $results}"""
    }

    fun bodyJson(): String {
        val html = images.joinToString("") { "<img src='$it'>" }
        return """{"id": "$id", "receivedAt": "$received", "htmlBody": [{"partId": "1", "type": "text/html"}],
                   "bodyValues": {"1": {"value": "<p>Hi</p>$html"}}}"""
    }
}
