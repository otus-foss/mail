package com.otusfoss.mail.feature.compose.data

import com.otusfoss.core.jmap.GetMethod
import com.otusfoss.core.jmap.JmapIds
import com.otusfoss.core.jmap.SetMethod
import com.otusfoss.core.jmap.SetResult
import com.otusfoss.core.jmap.jmapCallOr
import com.otusfoss.mail.core.mail.EmailType
import com.otusfoss.mail.core.mail.MailAccount
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/**
 * The blob ids of a draft's files in its stored copy. A server may name a file by the message that
 * holds it, as Stalwart does, and then the id goes when a save destroys that message. Write keeps
 * the ids it opened the draft with, so each save and send swaps in the ids of the newest copy.
 * They are kept by that copy's id for as long as the process runs.
 */
internal class DraftFiles {
    private val lock = Mutex()
    private val inCopy = mutableMapOf<String, Map<String, String>>()

    /** Creates [email] as [creationId] with its files from [previous], the draft's stored copy. */
    suspend fun create(
        account: MailAccount,
        creationId: String,
        email: JsonObject,
        previous: String?,
    ): SetResult {
        val ids = lock.withLock { inCopy[previous] }.orEmpty()
        val result = account.create(creationId, email.swapped(ids))
        // Another device may have deleted that copy, and the ids Write holds may still work.
        val isGone = ids.isNotEmpty() && result.notCreated[creationId]?.type == "blobNotFound"
        return if (isGone) account.create(creationId, email) else result
    }

    /**
     * Learns the ids of [email]'s files in [copy], as which it was stored in place of [previous].
     * False when the server did not answer, so [previous] still holds the only ids that work.
     */
    suspend fun learn(
        account: MailAccount,
        email: JsonObject,
        previous: String?,
        copy: String,
    ): Boolean {
        val sent = email.blobIds()
        val stored = if (sent.isEmpty()) emptyList() else account.filesIn(copy)
        if (stored == null) return false
        lock.withLock {
            inCopy -= previous.orEmpty()
            // The server lists the parts in the order they were sent (RFC 8621, section 4.1.4).
            if (stored.size == sent.size) inCopy[copy] = sent.zip(stored).toMap()
        }
        return true
    }

    /** The blob ids of the files in the Email [copy], in their order; null when the server did not answer. */
    private suspend fun MailAccount.filesIn(copy: String): List<String>? =
        jmapCallOr(null) { connection.call(GetMethod(EmailType, id, JmapIds.Of(listOf(copy)), PROPERTIES, ARGUMENTS)) }
            ?.list
            ?.flatMap { it.attachments.orEmpty() }
            ?.mapNotNull { it.blobId }

    private companion object {
        val PROPERTIES = listOf("id", "receivedAt", "attachments")
        val ARGUMENTS = mapOf("bodyProperties" to JsonArray(listOf(JsonPrimitive(BLOB_ID))))
    }
}

private suspend fun MailAccount.create(
    creationId: String,
    email: JsonObject,
): SetResult = connection.call(SetMethod(EmailType, id, create = mapOf(creationId to email)))

/** The blob ids of this Email's parts, in their order. */
private fun JsonElement.blobIds(): List<String> =
    when (this) {
        is JsonObject -> flatMap { (key, value) -> value.blobId(key)?.let(::listOf) ?: value.blobIds() }
        is JsonArray -> flatMap { it.blobIds() }
        else -> emptyList()
    }

/** This JSON with each blob id that [ids] has a newer one for replaced by it. */
private fun JsonObject.swapped(ids: Map<String, String>): JsonObject =
    JsonObject(mapValues { (key, value) -> ids[value.blobId(key)]?.let(::JsonPrimitive) ?: value.swapped(ids) })

private fun JsonElement.swapped(ids: Map<String, String>): JsonElement =
    when (this) {
        is JsonObject -> swapped(ids)
        is JsonArray -> JsonArray(map { it.swapped(ids) })
        else -> this
    }

private fun JsonElement.blobId(key: String): String? =
    (this as? JsonPrimitive)?.takeIf { key == BLOB_ID && it !is JsonNull }?.content

private const val BLOB_ID = "blobId"
