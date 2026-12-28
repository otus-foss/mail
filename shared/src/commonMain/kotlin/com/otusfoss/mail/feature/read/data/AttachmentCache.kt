package com.otusfoss.mail.feature.read.data

import com.otusfoss.core.storage.storedName
import com.otusfoss.mail.core.files.DownloadFolder
import com.otusfoss.mail.core.files.DownloadFolderException
import com.otusfoss.mail.core.files.GrowingFile
import com.otusfoss.mail.core.files.StoredEntry
import com.otusfoss.mail.core.files.StoredFile
import com.otusfoss.mail.core.files.StoredKey
import com.otusfoss.mail.core.files.TransferInterruptedException
import com.otusfoss.mail.core.messages.domain.MailAttachment
import com.otusfoss.mail.core.messages.domain.MailMessage
import com.otusfoss.mail.feature.read.domain.OfflineAttachments
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Attachments streamed from the server into [folder], one file per login, blob, and name. After
 * each download, [retention] makes room among the files the user does not keep. A download that
 * broke off continues at the next try. See docs/storage.md.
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

    override suspend fun fetchForThumbnail(
        message: MailMessage,
        file: MailAttachment,
    ): StoredFile? = fetch(message, file)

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
                folder.resume(key, file.name) { growing -> receive(message, file, growing, progress) }
            } catch (expected: DownloadFolderException) {
                null
            } catch (expected: TransferRefused) {
                null
            } catch (expected: TransferInterruptedException) {
                null
            }
        onDevice { retention.fitBudget(newest = key) }
        return written
    }

    /**
     * Streams [file] into [growing], after the bytes an earlier try left there. The message gives its
     * decoded size (RFC 8621, section 4.1.4): a server that sends more is stopped, so it cannot fill
     * the disk, and one that ends with less gave a file that is not whole. A size of 0 or less means
     * the server did not give one. Such a file may take up to the retention budget, since a larger one
     * would push every other unkept file out anyway. It never continues, because nothing tells whether
     * the server still has the same bytes.
     */
    private suspend fun receive(
        message: MailMessage,
        file: MailAttachment,
        growing: GrowingFile,
        progress: (Long) -> Unit,
    ) {
        val sized = file.size > 0
        val limit = if (sized) file.size else retention.budgetBytes
        if (growing.bytes >= file.size) growing.restart()
        val limited =
            object : GrowingFile by growing {
                override suspend fun append(piece: ByteArray) {
                    if (growing.bytes + piece.size > limit) throw TransferRefused()
                    growing.append(piece)
                    progress(growing.bytes)
                }
            }
        val reached = stream.stream(message, file, limited)
        val whole = reached && (!sized || growing.bytes == file.size)
        if (!whole) throw if (sized && !reached) TransferInterruptedException() else TransferRefused()
    }

    private suspend fun lockOf(key: StoredKey): Mutex = locks.withLock { fileLocks.getOrPut(key) { Mutex() } }

    /** Thrown while a file fills to discard it, when the server sent too much or it cannot continue. */
    private class TransferRefused : Exception()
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
