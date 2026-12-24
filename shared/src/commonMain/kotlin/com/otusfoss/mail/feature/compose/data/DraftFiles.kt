package com.otusfoss.mail.feature.compose.data

import com.otusfoss.core.jmap.GetMethod
import com.otusfoss.core.jmap.JmapException
import com.otusfoss.core.jmap.JmapIds
import com.otusfoss.core.jmap.SetMethod
import com.otusfoss.core.jmap.SetResult
import com.otusfoss.core.jmap.downloadStream
import com.otusfoss.core.jmap.jmapCallOr
import com.otusfoss.mail.core.mail.EmailType
import com.otusfoss.mail.core.mail.MailAccount
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.io.Buffer
import kotlinx.io.readByteArray
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/**
 * The newest blob ids of files in stored drafts. A server may name a file by the message that holds
 * it, as Stalwart does, and then the id goes when a save destroys that message. Write keeps the ids
 * it opened the draft with, so each save, send, and download asks here what the file is called now.
 * They are kept by login and by the id Write holds, for as long as the process runs.
 */
internal class DraftFiles {
    private val lock = Mutex()
    private val newest = mutableMapOf<FileKey, String>()

    /** The blob ids each held send was stored with, by the login and the copy's Email id. */
    private val held = mutableMapOf<Pair<String, String>, List<String>>()

    /** Creates [email] as [creationId] with the newest ids of its files. */
    suspend fun create(
        account: MailAccount,
        creationId: String,
        email: JsonObject,
    ): SetResult {
        val ids = newestOf(account, email.blobIds())
        val result = account.create(creationId, email.swapped(ids))
        // Another device may have deleted the newest copy, and the ids Write holds may still work.
        val isGone = ids.isNotEmpty() && result.notCreated[creationId]?.type == "blobNotFound"
        return if (isGone) account.create(creationId, email) else result
    }

    /**
     * Learns the ids of [email]'s files in [copy], as which it was stored. False when the server
     * did not say them all, so the copies stored before still hold the only ids that work.
     */
    suspend fun learn(
        account: MailAccount,
        email: JsonObject,
        copy: String,
    ): Boolean = learn(account, email.blobIds(), copy)

    private suspend fun learn(
        account: MailAccount,
        sent: List<String>,
        copy: String,
    ): Boolean {
        val stored = if (sent.isEmpty()) emptyList() else account.filesIn(copy)
        if (stored?.size != sent.size) return false
        // The server lists the parts in the order they were sent (RFC 8621, section 4.1.4).
        lock.withLock { newest += sent.map { FileKey(account.login.id, it) }.zip(stored) }
        return true
    }

    /**
     * Remembers what [email] was stored as [copy] with, for [learnHeld]. A held send asks the server
     * nothing more, since Undo waits for it to return.
     */
    suspend fun hold(
        account: MailAccount,
        email: JsonObject,
        copy: String,
    ) {
        val sent = email.blobIds()
        if (sent.isNotEmpty()) lock.withLock { held[account.login.id to copy] = sent }
    }

    /** [learn]s the ids of the files in [copy], a held send that became a draft again. */
    suspend fun learnHeld(
        account: MailAccount,
        copy: String,
    ) {
        lock.withLock { held.remove(account.login.id to copy) }?.let { learn(account, it, copy) }
    }

    /** Downloads the file Write knows as [blobId], by its newest id or else by that one. */
    suspend fun download(
        account: MailAccount,
        blobId: String,
        type: String,
        maxBytes: Long,
    ): ByteArray {
        val id = newestOf(account, listOf(blobId))[blobId] ?: blobId
        return try {
            account.bytes(id, type, maxBytes)
        } catch (gone: JmapException.BlobNotFound) {
            if (id == blobId) throw gone
            account.bytes(blobId, type, maxBytes)
        }
    }

    /** The newest id of each of [blobIds] that has one. */
    private suspend fun newestOf(
        account: MailAccount,
        blobIds: List<String>,
    ): Map<String, String> =
        lock.withLock {
            blobIds.mapNotNull { id -> newest[FileKey(account.login.id, id)]?.let { id to it } }.toMap()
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

/** A file by the [blobId] Write holds for it in the account of [loginId]; servers share no ids. */
private data class FileKey(
    val loginId: String,
    val blobId: String,
)

private suspend fun MailAccount.create(
    creationId: String,
    email: JsonObject,
): SetResult = connection.call(SetMethod(EmailType, id, create = mapOf(creationId to email)))

/**
 * The bytes of [blobId], streamed so that only [maxBytes] bounds them: an attachment may be larger
 * than the JMAP client lets one response be.
 */
private suspend fun MailAccount.bytes(
    blobId: String,
    type: String,
    maxBytes: Long,
): ByteArray {
    val received = Buffer()
    connection.downloadStream(id, blobId, type) { piece ->
        received.write(piece)
        if (received.size > maxBytes) throw JmapException.ResponseTooLarge(maxBytes)
    }
    return received.readByteArray()
}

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
