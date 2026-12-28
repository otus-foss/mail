package com.otusfoss.mail.feature.compose.domain

import com.otusfoss.mail.core.files.MAX_ATTACHMENT_BYTES
import com.otusfoss.mail.core.files.UploadException
import com.otusfoss.mail.core.files.UploadFailure
import com.otusfoss.mail.core.messages.domain.AttachmentBlob
import com.otusfoss.mail.core.messages.domain.accountId

/** Gives a draft's picture from where the device keeps it, or else from the download it is handed. */
typealias KeptPicture = suspend (AttachmentBlob, suspend () -> Result<ByteArray>) -> Result<ByteArray>

/** Uploads files to an account, for drafts to carry. */
fun interface AttachmentUploads {
    /** The server upload limit, capped by the device's in-memory file limit. */
    suspend fun maxBytes(accountId: String): Int = MAX_ATTACHMENT_BYTES

    /** Uploads [bytes] of [type] and returns the blob; a failed result holds an [UploadException]. */
    suspend fun upload(
        accountId: String,
        bytes: ByteArray,
        type: String,
    ): Result<AttachmentBlob>

    /** The bytes of [blob], at most [maxBytes], to upload them to another account. */
    suspend fun download(
        blob: AttachmentBlob,
        type: String,
        maxBytes: Int,
    ): Result<ByteArray> = Result.failure(UploadException(UploadFailure.Failed))
}
