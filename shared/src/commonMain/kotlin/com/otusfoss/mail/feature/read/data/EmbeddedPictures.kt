package com.otusfoss.mail.feature.read.data

import com.otusfoss.core.storage.KeyLife
import com.otusfoss.core.storage.TextCipher
import com.otusfoss.core.storage.storedName
import com.otusfoss.mail.core.files.DownloadFolder
import com.otusfoss.mail.core.files.StoredKey
import com.otusfoss.mail.core.files.write
import com.otusfoss.mail.core.messages.domain.AttachmentBlob
import com.otusfoss.mail.core.remoteimages.data.guarded
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * The pictures mail shows by `cid:`, kept in the attachments' [folder] so a mail opens again without
 * downloading them. A blob never changes, so a kept picture stays right. Unlike an attachment, which
 * another app may open, each is sealed by [cipher] and tied to its key, so a damaged or moved file
 * does not open and reads as missing. [retention] drops pictures before any attachment. See
 * docs/storage.md.
 */
class EmbeddedPictures(
    private val folder: DownloadFolder,
    private val retention: AttachmentRetention,
    private val cipher: TextCipher,
) {
    // Two opens of one mail must not write the same partial file at once.
    private val writes = Mutex()

    /** The picture kept under [key], marked as used now; null when none is or the device cannot read it. */
    suspend fun read(key: StoredKey): ByteArray? {
        val sealed =
            onDevice { folder.find(key)?.takeIf { it.bytes <= MAX_SEALED_BYTES }?.let { folder.read(key) } }
                ?: return null
        return guarded { cipher.openBytes(sealed, contextOf(key)) }.getOrNull()
    }

    /**
     * Keeps [bytes] under [key]; a device that cannot store them, such as a full one, keeps none. A
     * save that is cancelled, as when its account is removed, takes back what it wrote, so no
     * picture outlives the account. A key that lasts only this process seals nothing worth keeping.
     */
    suspend fun keep(
        key: StoredKey,
        bytes: ByteArray,
    ) {
        if (cipher.keyLife == KeyLife.ProcessOnly) return
        val sealed = guarded { cipher.sealBytes(bytes, contextOf(key)) }.getOrNull() ?: return
        writes.withLock {
            try {
                onDevice { folder.write(key, FILE_NAME) { append -> append(sealed) } }
            } catch (cancelled: CancellationException) {
                withContext(NonCancellable) { onDevice { folder.delete(key) } }
                throw cancelled
            }
        }
    }

    /** A saved draft's picture, from the device or else from [download]. A draft names its login only. */
    suspend fun draftPicture(
        blob: AttachmentBlob,
        download: suspend () -> Result<ByteArray>,
    ): Result<ByteArray> {
        val key = pictureKey(blob.accountId, blob.accountId, blob.blobId)
        read(key)?.let { return Result.success(it) }
        return download().onSuccess { if (it.size <= MAX_INLINE_BYTES) keep(key, it).also { fitBudget() } }
    }

    /** Makes room after pictures were kept, among the pictures alone while the attachments fit. */
    suspend fun fitBudget() {
        onDevice { retention.fitBudget(newest = null) }
    }

    private fun contextOf(key: StoredKey) = "embedded-picture:${key.group}/${key.id}"

    private companion object {
        const val FILE_NAME = "picture"

        /** The largest picture a mail shows, with room for any cipher's header, nonce, and tag. */
        const val MAX_SEALED_BYTES = MAX_INLINE_BYTES + 4096
    }
}

/** Where the picture [blobId] of [accountId] lives, beside the attachments of [loginId]. */
internal fun pictureKey(
    loginId: String,
    accountId: String,
    blobId: String,
) = StoredKey(storedName(loginId), PICTURE_PREFIX + storedName("$accountId/$blobId"))

/** Whether this file is an embedded picture, not an attachment. */
internal val StoredKey.isPicture: Boolean get() = id.startsWith(PICTURE_PREFIX)

private const val PICTURE_PREFIX = "picture-"
