package com.otusfoss.mail

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject

/**
 * The mail of a [FakeFolderServer]: each mailbox holds one message from Grace Hopper, alone in its
 * thread unless a test gives the inbox's [FakeFolderServer.replies]. The inbox's is `m1` and any
 * other mailbox's is `m1-<mailbox>`, titled by [FakeFolderServer.subjects]. The server keeps no
 * states, so `Email/changes`, `Thread/changes`, and `Email/queryChanges` cannot be calculated and
 * every load reads the lists again. Updates are accepted, so tests read what was sent from
 * [FakeFolderServer.calls]. Only keyword patches apply, as on a real server, so a reload during a
 * test keeps a message's read and flag marks.
 */
internal class FakeFolderMail(
    private val server: FakeFolderServer,
) {
    private var draftCount = 0
    private var keywords = mapOf<String, Set<String>>()

    /** The folders of each mail an `Email/set` has filed, which it keeps from then on. */
    private var filed = mapOf<String, Set<String>>()

    fun answer(
        method: String,
        arguments: JsonObject,
    ): JsonObject? =
        when (method) {
            "Email/query" -> query(arguments).takeUnless { refuses(arguments) }

            "Email/get" -> emails(arguments)

            "Thread/get" -> listResult("t", arguments.ids().orEmpty().mapNotNull(::thread))

            "Email/changes", "Thread/changes", "Email/queryChanges" -> null

            "Email/set" -> setEmails(arguments)

            // A sent message's delivery status; this server never submitted any.
            "EmailSubmission/query" -> buildJsonObject { put("ids", emptyList<String>().toJsonArray()) }

            "EmailSubmission/get" -> listResult("s", emptyList())

            else -> error("Unexpected call: $method")
        }

    private fun refuses(query: JsonObject): Boolean = server.refuseQueries || server.newsletters.refuses(query)

    /**
     * A sender's earlier mail for a `from` filter; nothing for mail with attachments; mail a rule's
     * `AND` filter finds; otherwise the message of each mailbox the filter names, as a list's or
     * count's `collapseThreads` query does.
     */
    private fun query(arguments: JsonObject): JsonObject {
        val filter = arguments["filter"] as? JsonObject ?: JsonObject(emptyMap())
        val boxes = mailboxesIn(filter)
        val ids =
            server.newsletters.query(filter) ?: when {
                "from" in filter -> server.senderFolders.indices.map { "$HISTORY$it" }
                WITH_FILES in filter.toString() -> emptyList()
                arguments["collapseThreads"] != TRUE && filter["operator"] == AND -> ruleMatches(boxes)
                else -> boxes.map { threadOf(emailIdIn(it)).last() }
            }
        val position = arguments["position"]?.jsonPrimitive?.int ?: 0
        val limit = arguments["limit"]?.jsonPrimitive?.int ?: ids.size
        return buildJsonObject {
            put("queryState", "q")
            put("ids", ids.drop(position).take(limit).toJsonArray())
            put("position", position)
            put("total", ids.size)
        }
    }

    /** The inbox mail a rule finds: [FakeFolderServer.olderMail], which the moved message already left. */
    private fun ruleMatches(boxes: Set<String>): List<String> =
        if (INBOX in boxes) server.olderMail.toList() else emptyList()

    private fun emails(arguments: JsonObject): JsonObject {
        val ids = arguments.ids().orEmpty()
        val properties = (arguments["properties"] as? JsonArray)?.strings().orEmpty()
        // An open message asks for its HTML body; these messages have none.
        val found = if ("htmlBody" in properties) emptyList() else ids.mapNotNull(::email)
        return buildJsonObject {
            // A later check sees that mail arrived once a test adds a reply.
            put("state", "e${server.replies.size}")
            put("list", JsonArray(found))
            put("notFound", (ids - found.map { it.id }.toSet()).toJsonArray())
        }
    }

    private fun email(id: String): JsonObject? =
        server.newsletters.email(id) ?: when {
            id.startsWith(HISTORY) -> historyEmail(id)
            id in server.replies -> graceEmail(id, INBOX)
            id.startsWith(DRAFT) && id in keywords -> graceEmail(id, server.draftsFolder.orEmpty())
            id == INBOX_EMAIL || id.startsWith(FOLDER_EMAIL) -> graceEmail(id, mailboxOf(id))
            else -> null
        }

    /** An earlier message from the sender, with only the folder [FakeFolderServer.senderFolders] gives it. */
    private fun historyEmail(id: String): JsonObject? =
        id.removePrefix(HISTORY).toIntOrNull()?.let(server.senderFolders::getOrNull)?.let { folder ->
            buildJsonObject {
                put("id", id)
                putJsonObject("mailboxIds") { put(folder, true) }
            }
        }

    private fun graceEmail(
        id: String,
        mailbox: String,
    ): JsonObject =
        buildJsonObject {
            put("id", id)
            put("threadId", if (id in server.replies) "T$INBOX_EMAIL" else "T$id")
            putJsonObject("mailboxIds") { folders(id, mailbox).forEach { put(it, true) } }
            putJsonArray("from") {
                add(
                    buildJsonObject {
                        put("name", "Grace Hopper")
                        put("email", "grace@example.org")
                    },
                )
            }
            putJsonObject("keywords") { keywords[id].orEmpty().forEach { put(it, true) } }
            put("subject", server.subjects[mailbox] ?: "Welcome")
            put("receivedAt", receivedAt(id))
            put("preview", "Hello")
        }

    private fun folders(
        emailId: String,
        mailbox: String,
    ): Set<String> = filed[emailId] ?: (listOf(mailbox) + server.alsoIn).toSet()

    private fun thread(id: String): JsonObject? =
        email(id.removePrefix("T"))?.let {
            buildJsonObject {
                put("id", id)
                put("emailIds", threadOf(id.removePrefix("T")).toJsonArray())
            }
        }

    /** The ids of the conversation of [emailId], oldest first as a server lists them. */
    private fun threadOf(emailId: String): List<String> =
        if (emailId == INBOX_EMAIL) (server.replies.keys + emailId).sortedBy(::receivedAt) else listOf(emailId)

    private fun receivedAt(emailId: String): String = server.replies[emailId] ?: "2026-10-04T09:30:00Z"

    /**
     * Drafts get the ids `draft1`, `draft2`, and so on. Older mail a rule moves leaves
     * [FakeFolderServer.olderMail].
     */
    private fun setEmails(arguments: JsonObject): JsonObject =
        buildJsonObject {
            put("newState", "e2")
            (arguments["create"] as? JsonObject)?.let { creates ->
                val ids = creates.mapValues { "$DRAFT${++draftCount}" }
                keywords += ids.entries.associate { (name, id) -> id to creates.keywordsOf(name) }
                put("created", JsonObject(ids.mapValues { (_, id) -> buildJsonObject { put("id", id) } }))
            }
            (arguments["update"] as? JsonObject)?.let { updates ->
                if (server.refuseUpdates) {
                    put("notUpdated", JsonObject(updates.mapValues { FORBIDDEN }))
                } else {
                    server.olderMail -= updates.keys
                    keywords +=
                        updates.mapValues { (id, patch) ->
                            patched(keywords[id].orEmpty(), patch.jsonObject, KEYWORD_PATH)
                        }
                    filed +=
                        updates
                            .filterValues { patch -> patch.jsonObject.keys.any { it.startsWith(FOLDER_PATH) } }
                            .mapValues { (id, patch) ->
                                patched(folders(id, mailboxOf(id)), patch.jsonObject, FOLDER_PATH)
                            }
                    put("updated", JsonObject(updates.mapValues { JsonNull }))
                }
            }
            (arguments["destroy"] as? JsonArray)?.let {
                keywords -= it.strings().toSet()
                put("destroyed", it)
            }
        }

    private companion object {
        const val INBOX = "a"
        const val INBOX_EMAIL = "m1"
        const val FOLDER_EMAIL = "m1-"
        const val HISTORY = "h"
        const val DRAFT = "draft"
        const val WITH_FILES = "\"hasAttachment\":true"
        val TRUE = JsonPrimitive(true)
        val AND = JsonPrimitive("AND")
        val FORBIDDEN = buildJsonObject { put("type", "forbidden") }

        fun emailIdIn(mailbox: String) = if (mailbox == INBOX) INBOX_EMAIL else FOLDER_EMAIL + mailbox

        fun mailboxOf(emailId: String) = if (emailId == INBOX_EMAIL) INBOX else emailId.removePrefix(FOLDER_EMAIL)
    }
}

/** The keywords of the email an `Email/set` creates as [name]. */
private fun JsonObject.keywordsOf(name: String): Set<String> =
    getValue(name)
        .jsonObject["keywords"]
        ?.jsonObject
        ?.keys
        .orEmpty()

/** [names] after an `Email/set` [patch]: `<path><name>` set to true adds the name, null removes it. */
private fun patched(
    names: Set<String>,
    patch: JsonObject,
    path: String,
): Set<String> =
    patch
        .filterKeys { it.startsWith(path) }
        .entries
        .fold(names) { kept, (key, value) ->
            val name = key.removePrefix(path)
            if (value == JsonNull) kept - name else kept + name
        }

private const val KEYWORD_PATH = "keywords/"
private const val FOLDER_PATH = "mailboxIds/"

/** The mailboxes a filter names: an AND's first condition holds them, and an OR lists them. */
private fun mailboxesIn(filter: JsonObject): Set<String> {
    val conditions = filter["conditions"]?.jsonArray.orEmpty().map { it.jsonObject }
    return when {
        "inMailbox" in filter -> setOf(filter.getValue("inMailbox").jsonPrimitive.content)
        filter["operator"] == JsonPrimitive("AND") -> conditions.firstOrNull()?.let(::mailboxesIn).orEmpty()
        else -> conditions.flatMap(::mailboxesIn).toSet()
    }
}
