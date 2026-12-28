package com.otusfoss.mail.feature.read.domain

import com.otusfoss.mail.core.files.StoredFile
import com.otusfoss.mail.core.messages.domain.MailAttachment
import com.otusfoss.mail.core.messages.domain.MailMessage

/**
 * Attachments downloaded to the device, and the ones the user keeps offline. A download streams to
 * the app's private storage, so a file of any size fits; see docs/storage.md. Cancelling the
 * caller stops a download and leaves nothing of it behind.
 */
interface OfflineAttachments {
    /**
     * [file] on the device, downloaded first unless a copy is there. [progress] gets the bytes
     * received so far. Null when the server or the device failed.
     */
    suspend fun fetch(
        message: MailMessage,
        file: MailAttachment,
        progress: (Long) -> Unit = {},
    ): StoredFile?

    /**
     * [file] on the device as [fetch] gives it, for a thumbnail. It is a call of its own because the
     * app counts each [fetch] as something the user waits for.
     */
    suspend fun fetchForThumbnail(
        message: MailMessage,
        file: MailAttachment,
    ): StoredFile?

    /** Whether the user keeps [file] offline. */
    suspend fun isKept(
        message: MailMessage,
        file: MailAttachment,
    ): Boolean

    /**
     * Keeps [file] offline, so trimming leaves it and it stays after restarts, downloading it first
     * when needed. Null when it could not be had.
     */
    suspend fun keep(
        message: MailMessage,
        file: MailAttachment,
        progress: (Long) -> Unit = {},
    ): StoredFile?

    /** Deletes [file]'s copy from the device, kept or not. False when the device failed. */
    suspend fun remove(
        message: MailMessage,
        file: MailAttachment,
    ): Boolean
}
