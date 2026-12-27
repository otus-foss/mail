package com.otusfoss.mail.testing

import kotlinx.io.IOException
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/** [SUBMISSION_SESSION] with blob download and upload endpoints, which [stalwartLike] serves. */
internal val BLOB_SESSION =
    SUBMISSION_SESSION.replaceFirst(
        "{",
        """{"downloadUrl": "/download/{accountId}/{blobId}/{name}?type={type}",
            "uploadUrl": "/upload/{accountId}/", """,
    )

/** Names a file by its place in the [copies] that hold it, and forgets the name with the copy, as Stalwart does. */
internal class CopyNamingServer {
    /** The blob ids each stored copy was made of, by its id. */
    val copies = mutableMapOf("opened" to listOf("u1", "u2"))
    val uploads = mutableSetOf<String>()

    /** The copies another client sent in place, which keep their ids. */
    val sent = mutableSetOf<String>()
    var refusesReads = false
    var refusesUploads = false
    var listsFiles = true

    /** How often it was asked what it calls the files of a copy. */
    var fileReads = 0
        private set
    private var stored = 0
    private val described = mutableMapOf<String, List<String>>()
    private val contents = mutableMapOf("opened-0" to "u1", "opened-1" to "u2")

    /** The bytes of each file the server can still name, by its blob id. */
    val blobs: Map<String, ByteArray> =
        object : AbstractMap<String, ByteArray>() {
            override val entries get() =
                contents
                    .filterKeys { it in named() }
                    .mapValues { it.value.encodeToByteArray() }
                    .entries
        }

    /** The contents of the files in each stored copy, by its id. */
    fun contentsOfCopies(): Map<String, List<String>> =
        copies.mapValues { (id, files) -> files.indices.map { contents.getValue("$id-$it") } }

    private fun named(): List<String> = copies.flatMap { (id, files) -> files.indices.map { "$id-$it" } } + uploads

    /** Takes [content] as a new upload and returns its blob id; null when it refuses uploads. */
    fun upload(content: ByteArray): String? {
        if (refusesUploads) return null
        val id = "upload${uploads.size + 1}"
        uploads += id
        contents[id] = content.decodeToString()
        return id
    }

    fun answer(body: String): String =
        answerEach(body) { method, arguments, _ ->
            when (method) {
                "Mailbox/get" -> """{"state": "m", "list": [$FOLDERS]}"""
                "Mailbox/changes" -> mailboxChanges(arguments).toString()
                "Identity/get" -> """{"state": "i", "list": [{"id": "i1", "email": "ada@example.org"}]}"""
                "EmailSubmission/set" -> submit(arguments)
                "Email/get" -> get(arguments)
                "Email/set" -> set(arguments)
                else -> error("Unexpected call: $method")
            }
        }

    private fun get(arguments: JsonObject): String {
        if ("attachments" in arguments["properties"].toString()) fileReads++
        if (refusesReads) throw IOException("The network is down")
        val id =
            arguments
                .getValue("ids")
                .jsonArray
                .single()
                .jsonPrimitive.content
        val files = copies[id].orEmpty().takeIf { listsFiles }.orEmpty()
        val parts =
            files.indices.joinToString {
                val named = described[id]?.getOrNull(it) ?: ""
                val size = contents["$id-$it"]?.length ?: 0
                """{"blobId": "$id-$it", "size": $size$named}"""
            }
        val email = """{"id": "$id", "receivedAt": "2026-10-31T12:00:00Z", "attachments": [$parts],
            "keywords": {${"\"\$draft\": true".takeIf { id !in sent }.orEmpty()}}}"""
        return """{"state": "e", "list": [${email.takeIf { id in copies }.orEmpty()}]}"""
    }

    /** Takes every submission, and every change of one, such as a cancel. */
    private fun submit(arguments: JsonObject): String =
        """{"newState": "s", "created": {"send": {"id": "s1"}}, "updated": ${updated(arguments)}}"""

    private fun updated(arguments: JsonObject): String =
        arguments["update"]
            ?.jsonObject
            ?.keys
            .orEmpty()
            .joinToString(prefix = "{", postfix = "}") { """"$it": null""" }

    private fun set(arguments: JsonObject): String {
        arguments["destroy"]?.jsonArray?.forEach { copies -= it.jsonPrimitive.content }
        val email =
            arguments["create"]?.jsonObject?.get("draft")
                ?: return """{"newState": "e", "updated": ${updated(arguments)}}"""
        val parts = fileParts(email)
        val files = parts.map { it.getValue("blobId").jsonPrimitive.content }
        if (!named().containsAll(files)) return GONE
        val id = "copy${++stored}"
        copies[id] = files
        described[id] =
            parts.map { part ->
                DESCRIBED.mapNotNull { key -> part[key]?.let { """, "$key": $it""" } }.joinToString("")
            }
        files.forEachIndexed { index, file -> contents["$id-$index"] = contents.getValue(file) }
        return """{"newState": "e", "created": {"draft": {"id": "$id"}}}"""
    }

    /** The parts of [json] that name a blob, in their order. */
    private fun fileParts(json: JsonElement): List<JsonObject> =
        when (json) {
            is JsonObject -> if ("blobId" in json) listOf(json) else json.values.flatMap(::fileParts)
            is JsonArray -> json.flatMap(::fileParts)
            else -> emptyList()
        }

    private companion object {
        const val FOLDERS = """{"id": "dr", "role": "drafts"}, {"id": "se", "role": "sent"}"""
        const val GONE = """{"newState": "e", "notCreated": {"draft": {"type": "blobNotFound"}}}"""
        val DESCRIBED = listOf("name", "type", "cid")
    }
}
