package com.otusfoss.mail

import kotlinx.coroutines.CompletableDeferred
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.add
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject

/**
 * A newsletter's last mail, from a sender the server confirmed. It is left by mail only, so no test
 * reaches a sender's server.
 */
data class FakeNewsletter(
    val id: String,
    val name: String,
    val address: String,
    val day: String,
    val leavable: Boolean = true,
) {
    internal fun email(): JsonObject =
        buildJsonObject {
            val domain = address.substringAfter('@')
            put("id", id)
            put("threadId", "T$id")
            putJsonObject("mailboxIds") { put("a", true) }
            putJsonArray("from") {
                add(
                    buildJsonObject {
                        put("name", name)
                        put("email", address)
                    },
                )
            }
            put("subject", "News from ${name.ifEmpty { address }}")
            put("preview", "What happened this week")
            put("receivedAt", "${day}T09:30:00Z")
            put("header:List-Id:asText", "<${address.substringBefore('@')}.example.org>")
            putJsonArray("header:Authentication-Results:asRaw:all") {
                add("mail.example.org; dmarc=pass header.from=$domain")
            }
            if (leavable) putJsonArray("header:List-Unsubscribe:asURLs") { add("mailto:leave@$domain") }
        }
}

/**
 * The newsletter mail of a [FakeFolderServer], which the newsletter scan and a sender's list find.
 * With none, the server's other mail is all there is.
 */
class FakeNewsletters {
    /** Newest first. */
    var mail = listOf<FakeNewsletter>()

    /** While set and open, the scan waits for it. */
    var gate: CompletableDeferred<Unit>? = null

    /** Whether the server refuses every scan. */
    var refused = false

    internal suspend fun hold(body: String) {
        if (SCAN in body) gate?.await()
    }

    internal fun refuses(arguments: JsonObject): Boolean = refused && SINCE in arguments.toString()

    /** The ids [filter] finds here; null for a query about other mail. */
    internal fun query(filter: JsonObject): List<String>? {
        val asked = filter.toString()
        if (SCAN in asked) return mail.map { it.id }
        return mail.filter { it.address.isNotEmpty() && it.address in asked }.map { it.id }.ifEmpty { null }
    }

    internal fun email(id: String): JsonObject? = mail.firstOrNull { it.id == id }?.email()

    private companion object {
        /** Only the scan asks for mail by date, and first for mail with a list header. */
        const val SINCE = "\"after\""
        const val SCAN = "\"header\":"
    }
}
