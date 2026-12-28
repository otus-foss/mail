package com.otusfoss.mail.feature.read.data

import com.otusfoss.core.storage.storedName
import com.otusfoss.mail.core.files.DownloadFolder
import com.otusfoss.mail.core.files.DownloadFolderException
import com.otusfoss.mail.core.files.StoredEntry
import com.otusfoss.mail.core.files.StoredFile
import com.otusfoss.mail.core.files.StoredKey
import com.otusfoss.mail.core.messages.domain.MailAttachment
import com.otusfoss.mail.core.messages.domain.MailMessage
import com.otusfoss.mail.feature.read.domain.OfflineAttachments
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Attachments streamed from the server into [folder], one file per login, blob, and name. After
 * each download, [retention] makes room among the files the user does not keep. See
 * docs/storage.md.
 */
class AttachmentCache(
    private val stream: AttachmentStream,
    private val folder: DownloadFolder,
    private val retention: AttachmentRetention = AttachmentRetention(folder),
) : OfflineAttachments {
    // One lock per file, so a thumbnail and an Open of one file download it once. A few bytes per
    // file opened while the process runs.
    private val locks = Mutex()
    private val fileLocks = mutableMapOf<StoredKey, Mutex>()

    override suspend fun fetch(
        message: MailMessage,
        file: MailAttachment,
        progress: (Long) -> Unit,
    ): StoredFile? = entry(message, file, progress)?.let { file.stored(it) }

    override suspend fun bytes(
        message: MailMessage,
        file: MailAttachment,
    ): ByteArray? {
        val entry = entry(message, file) {} ?: return null
        return onDevice { folder.read(entry.key) }
    }

    override suspend fun isKept(
        message: MailMessage,
        file: MailAttachment,
    ): Boolean = onDevice { folder.find(keyOf(message, file)) }?.kept ?: false

    override suspend fun keep(
        message: MailMessage,
        file: MailAttachment,
        progress: (Long) -> Unit,
    ): StoredFile? {
        val entry = entry(message, file, progress) ?: return null
        val marked = onDevice { retention.keep(entry.key) } ?: false
        return if (marked) file.stored(entry.copy(kept = true)) else null
    }

    override suspend fun remove(
        message: MailMessage,
        file: MailAttachment,
    ): Boolean = onDevice { folder.delete(keyOf(message, file)) } != null

    private suspend fun entry(
        message: MailMessage,
        file: MailAttachment,
        progress: (Long) -> Unit,
    ): StoredEntry? {
        val key = keyOf(message, file)
        return lockOf(key).withLock { onDevice { folder.find(key) } ?: download(key, message, file, progress) }
    }

    private suspend fun download(
        key: StoredKey,
        message: MailMessage,
        file: MailAttachment,
        progress: (Long) -> Unit,
    ): StoredEntry? {
        val written =
            try {
                folder.write(key, file.name) { append -> receive(message, file, append, progress) }
            } catch (expected: DownloadFolderException) {
                null
            } catch (expected: TransferFailed) {
                null
            }
        if (written != null) onDevice { retention.fitBudget(newest = key) }
        return written
    }

    /**
     * Streams [file] into [append]. The message gives its decoded size (RFC 8621, section 4.1.4):
     * a server that sends more is stopped, and one that sends less gave a file that is not whole.
     * A size of 0 or less means the server did not give one. Such a file may take up to the
     * retention budget, since a larger one would push every other unkept file out anyway.
     */
    private suspend fun receive(
        message: MailMessage,
        file: MailAttachment,
        append: suspend (ByteArray) -> Unit,
        progress: (Long) -> Unit,
    ) {
        val limit = file.size.takeIf { it > 0 } ?: retention.budgetBytes
        var received = 0L
        val reached =
            stream.stream(message, file) { piece ->
                received += piece.size
                if (received > limit) throw TransferFailed()
                append(piece)
                progress(received)
            }
        if (!reached || (file.size > 0 && received != file.size)) throw TransferFailed()
    }

    private suspend fun lockOf(key: StoredKey): Mutex = locks.withLock { fileLocks.getOrPut(key) { Mutex() } }

    /** Thrown inside a write to discard it, when the server failed or sent too much. */
    private class TransferFailed : Exception()
}

private fun keyOf(
    message: MailMessage,
    file: MailAttachment,
) = file.storedKey(message.location.accountId)

/** Where this file of [loginId]'s mail lives: a folder per login, and one per blob and name in it. */
internal fun MailAttachment.storedKey(loginId: String) = StoredKey(storedName(loginId), storedName("$blobId/$name"))

private fun MailAttachment.stored(entry: StoredEntry) = StoredFile(entry.path, name, type, entry.bytes, entry.kept)

/** [block]'s result; null when the device failed to store or read. */
internal inline fun <T> onDevice(block: () -> T): T? =
    try {
        block()
    } catch (expected: DownloadFolderException) {
        null
    }
