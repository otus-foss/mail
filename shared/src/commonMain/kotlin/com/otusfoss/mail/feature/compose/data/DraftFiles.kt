package com.otusfoss.mail.feature.compose.data

import com.otusfoss.core.jmap.GetMethod
import com.otusfoss.core.jmap.JmapException
import com.otusfoss.core.jmap.JmapIds
import com.otusfoss.core.jmap.SetMethod
import com.otusfoss.core.jmap.SetResult
import com.otusfoss.core.jmap.downloadStream
import com.otusfoss.core.jmap.jmapCallOr
import com.otusfoss.mail.core.mail.EmailBodyPart
import com.otusfoss.mail.core.mail.EmailType
import com.otusfoss.mail.core.mail.MailAccount
import com.otusfoss.mail.core.messages.domain.Draft
import com.otusfoss.mail.core.messages.domain.DraftAttachment
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.io.Buffer
import kotlinx.io.readByteArray
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlin.time.Clock
import kotlin.time.Duration.Companion.hours
import kotlin.time.Instant

/**
 * The newest blob ids of files in stored drafts. A server may name a file by the message that holds
 * it, as Stalwart does, and then the id goes when a save destroys that message. Write keeps the ids
 * it opened the draft with, so each save, send, and download asks here what the file is called now.
 * They are kept by login and by the id Write holds, for as long as the process runs.
 */
internal class DraftFiles(
    private val now: () -> Instant = { Clock.System.now() },
) {
    private val lock = Mutex()
    private val newest = mutableMapOf<FileKey, String>()

    /** What each held send was stored with, by the login and the copy's Email id. */
    private val held = mutableMapOf<Pair<String, String>, HeldFiles>()

    /** Creates [email], made of [draft], as [creationId] with the newest ids of its files. */
    suspend fun create(
        account: MailAccount,
        creationId: String,
        email: JsonObject,
        draft: Draft,
    ): SetResult {
        val ids = newestOf(account, email.blobIds())
        var result = account.create(creationId, email.swapped(ids))
        // Another device may have deleted the newest copy, and the ids Write holds may still work.
        if (ids.isNotEmpty() && result.missesFiles(creationId)) result = account.create(creationId, email)
        if (!result.missesFiles(creationId)) return result
        // A restart forgets the newest ids, but the copy this one replaces still holds the files.
        val stored = account.idsInReplacedCopy(draft)
        return if (stored.isEmpty()) result else account.create(creationId, email.swapped(stored))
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
     * Remembers what [email] was stored as [copy] with, for [learnHeld], until well after the server
     * sends it at [release]. A held send asks the server nothing more, since Undo waits for it to
     * return.
     */
    suspend fun hold(
        account: MailAccount,
        email: JsonObject,
        copy: String,
        release: Instant,
    ) {
        val sent = email.blobIds()
        lock.withLock {
            // A send that went can no longer be canceled, so nothing asks for its files.
            held.values.removeAll { now() > it.release + KEPT_AFTER_RELEASE }
            if (sent.isNotEmpty()) held[account.login.id to copy] = HeldFiles(sent, release)
        }
    }

    /** [learn]s the ids of the files in [copy], a held send that became a draft again. */
    suspend fun learnHeld(
        account: MailAccount,
        copy: String,
    ) {
        lock.withLock { held.remove(account.login.id to copy) }?.let { learn(account, it.blobIds, copy) }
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
    private suspend fun MailAccount.filesIn(copy: String): List<String>? = partsIn(copy)?.mapNotNull { it.blobId }

    /** The files of the Email [copy], in their order; null when the server did not answer. */
    private suspend fun MailAccount.partsIn(copy: String): List<EmailBodyPart>? =
        jmapCallOr(null) { connection.call(GetMethod(EmailType, id, JmapIds.Of(listOf(copy)), PROPERTIES, ARGUMENTS)) }
            ?.list
            ?.flatMap { it.attachments.orEmpty() }

    /** What [draft]'s files are called in the copy it replaces, by the id it holds for them. */
    private suspend fun MailAccount.idsInReplacedCopy(draft: Draft): Map<String, String> {
        val parts = draft.emailId?.let { partsIn(it) } ?: return emptyMap()
        return (draft.attachments + draft.signature.images).idsAmong(parts)
    }

    private companion object {
        val PROPERTIES = listOf("id", "receivedAt", "attachments")
        val ARGUMENTS =
            mapOf("bodyProperties" to JsonArray(listOf(BLOB_ID, "name", "type", "size", "cid").map(::JsonPrimitive)))
    }
}

/**
 * The id in [parts] of each file they hold beyond doubt: an inline one by its Content-ID, another
 * by its name, type, and size, where as many files as parts share them, in their order.
 */
private fun List<DraftAttachment>.idsAmong(parts: List<EmailBodyPart>): Map<String, String> {
    val byCid = parts.associateBy { it.cid }
    val byLooks = parts.filter { it.cid == null }.groupBy { Triple(it.name.orEmpty(), it.type, it.size) }
    val (inline, files) = partition { it.inline }
    val named =
        files.groupBy { Triple(it.name, it.type, it.size) }.flatMap { (looks, alike) ->
            byLooks[looks]?.takeIf { it.size == alike.size }?.let(alike::zip).orEmpty()
        }
    return (inline.map { it to byCid[it.cid] } + named)
        .mapNotNull { (file, part) -> file.blob?.blobId?.let { old -> part?.blobId?.let { old to it } } }
        .toMap()
}

private fun SetResult.missesFiles(creationId: String): Boolean = notCreated[creationId]?.type == "blobNotFound"

private class HeldFiles(
    val blobIds: List<String>,
    val release: Instant,
)

/** Room for a server that sends late, or a device clock that runs ahead of it. */
private val KEPT_AFTER_RELEASE = 1.hours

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
