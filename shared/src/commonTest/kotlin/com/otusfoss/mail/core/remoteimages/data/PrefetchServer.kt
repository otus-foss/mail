package com.otusfoss.mail.core.remoteimages.data

import com.otusfoss.mail.testing.answerEach
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonPrimitive

/**
 * Ada's mail server for the relay route's tests: an inbox `i`, Spam `j`, Trash `t`, Drafts `d`, and
 * Sent `s`. Mail added with [deliver] shows as created in the next `Email/changes`; [move] and
 * [destroy] change it later. [during] runs inside each answer, as a removal racing a run would.
 */
internal class PrefetchServer {
    private val mail = mutableMapOf<String, TestMail>()
    private var created = emptyList<String>()
    private var state = 1
    val methods = mutableListOf<String>()

    /** How many `Email/get` requests asked for bodies. */
    var bodyRequests = 0

    /** The emails whose bodies come back in a form that does not read. */
    var unreadableBodies = emptySet<String>()
    var during: () -> Unit = {}

    /** How many created ids one `Email/changes` page holds, or all of them while null. */
    var pageSize: Int? = null

    /** Answers the next `Email/changes` with `cannotCalculateChanges`, as a server that forgot the state. */
    var forgotState = false

    fun deliver(vararg added: TestMail) {
        added.forEach { mail[it.id] = it }
        created = created + added.map { it.id }
    }

    fun move(
        id: String,
        mailbox: String,
    ) {
        mail[id] = mail.getValue(id).copy(mailbox = mailbox)
    }

    fun destroy(id: String) {
        mail.remove(id)
    }

    fun answer(body: String): String {
        during()
        if (forgotState && "Email/changes" in body) {
            forgotState = false
            state++
            methods += "Email/changes"
            return """{"methodResponses": [["error", {"type": "cannotCalculateChanges"}, "c0"]]}"""
        }
        return answerEach(body) { method, arguments, _ ->
            methods += method
            when (method) {
                "Email/changes" -> changes()
                "Mailbox/get" -> MAILBOXES
                "Mailbox/changes" -> NO_MAILBOX_CHANGES
                "Email/get" -> emails(arguments)
                else -> error("unexpected $method")
            }
        }
    }

    private fun changes(): String {
        val page = pageSize?.let { created.take(it) } ?: created
        created = created.drop(page.size)
        val answer =
            """{"oldState": "e$state", "newState": "e${state + 1}", "hasMoreChanges": ${created.isNotEmpty()},
               "created": [${page.joinToString { "\"$it\"" }}], "updated": [], "destroyed": []}"""
        state++
        return answer
    }

    private fun emails(arguments: JsonObject): String {
        val ids = arguments.getValue("ids").jsonArray.map { it.jsonPrimitive.content }
        val asked = arguments["properties"]?.jsonArray?.map { it.jsonPrimitive.content }
        if (asked?.contains("htmlBody") == true) bodyRequests++
        val broken = asked?.contains("htmlBody") == true
        val list =
            ids.mapNotNull { mail[it] }.map {
                if (broken &&
                    it.id in unreadableBodies
                ) {
                    """{"htmlBody": 7}"""
                } else {
                    it.json(asked)
                }
            }
        return """{"state": "e$state", "list": [${list.joinToString()}], "notFound": []}"""
    }

    private companion object {
        const val NO_MAILBOX_CHANGES =
            """{"oldState": "b1", "newState": "b1", "hasMoreChanges": false, "created": [], "updated": [], "destroyed": []}"""
        const val MAILBOXES =
            """{"state": "b1", "list": [{"id": "i", "name": "Inbox", "role": "inbox"},
               {"id": "j", "name": "Junk", "role": "junk"}, {"id": "t", "name": "Trash", "role": "trash"},
               {"id": "d", "name": "Drafts", "role": "drafts"}, {"id": "s", "name": "Sent", "role": "sent"},
               {"id": "jj", "name": "Old spam", "parentId": "j"}]}"""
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
    val draft: Boolean = false,
) {
    /** This email with only the [asked] properties, as JMAP servers answer; every one when null. */
    fun json(asked: List<String>?): String =
        properties()
            .filterKeys { asked == null || it in asked }
            .entries
            .joinToString(prefix = "{", postfix = "}") { (name, value) -> "\"$name\": $value" }

    private fun properties(): Map<String, String> {
        val keywords =
            when {
                draft -> """{"${'$'}draft": true}"""
                read -> """{"${'$'}seen": true}"""
                else -> "{}"
            }
        val domain = sender.substringAfter('@')
        val results = if (verified) """["mx.example.org; dmarc=pass header.from=$domain"]""" else "[]"
        val html = images.joinToString("") { "<img src='$it'>" }
        return mapOf(
            "id" to "\"$id\"",
            "mailboxIds" to """{"$mailbox": true}""",
            "keywords" to keywords,
            "from" to """[{"email": "$sender"}]""",
            "receivedAt" to "\"$received\"",
            "header:Authentication-Results:asRaw:all" to results,
            "htmlBody" to """[{"partId": "1", "type": "text/html"}]""",
            "bodyValues" to """{"1": {"value": "<p>Hi</p>$html"}}""",
        )
    }
}
