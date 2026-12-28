package com.otusfoss.mail.feature.compose.data

import com.otusfoss.core.jmap.JmapConnections
import com.otusfoss.core.jmap.JmapException
import com.otusfoss.core.jmap.login.LoginStoreException
import com.otusfoss.mail.core.files.MAX_ATTACHMENT_BYTES
import com.otusfoss.mail.core.files.UploadException
import com.otusfoss.mail.core.files.UploadFailure
import com.otusfoss.mail.core.mail.MailAccount
import com.otusfoss.mail.core.mail.mailAccount
import com.otusfoss.mail.core.messages.domain.AttachmentBlob
import com.otusfoss.mail.feature.compose.domain.AttachmentUploads
import com.otusfoss.mail.feature.compose.domain.KeptPicture

/**
 * Uploads attachments to the account's blob endpoint (RFC 8620, section 6.1). A file larger than
 * the session's `maxSizeUpload` fails as [UploadFailure.TooLarge] before anything is sent.
 * A download finds a stored draft's file by its newest id in [files].
 */
class JmapAttachmentUploads internal constructor(
    private val connections: JmapConnections,
    private val files: DraftFiles,
    private val kept: KeptPicture? = null,
) : AttachmentUploads {
    override suspend fun maxBytes(accountId: String): Int =
        try {
            val account = connections.mailAccount(accountId) ?: throw UploadException(UploadFailure.Failed)
            (account.session.maxSizeUpload ?: MAX_ATTACHMENT_BYTES.toLong())
                .coerceIn(0L, MAX_ATTACHMENT_BYTES.toLong())
                .toInt()
        } catch (error: JmapException) {
            throw UploadException(UploadFailure.Failed, error)
        } catch (error: LoginStoreException) {
            throw UploadException(UploadFailure.Failed, error)
        }

    override suspend fun upload(
        accountId: String,
        bytes: ByteArray,
        type: String,
    ): Result<AttachmentBlob> =
        attempt(accountId) { AttachmentBlob(accountId, it.connection.upload(it.id, bytes, type).blobId) }

    override suspend fun download(
        blob: AttachmentBlob,
        type: String,
        maxBytes: Int,
    ): Result<ByteArray> {
        val fetch = suspend { attempt(blob.accountId) { files.download(it, blob.blobId, type, maxBytes.toLong()) } }
        return kept?.takeIf { type.startsWith("image/") }?.invoke(blob, fetch) ?: fetch()
    }

    /** What [transfer] gives on the account of [accountId]; a failed result holds an [UploadException]. */
    private suspend fun <T> attempt(
        accountId: String,
        transfer: suspend (MailAccount) -> T,
    ): Result<T> =
        try {
            val account = connections.mailAccount(accountId) ?: throw UploadException(UploadFailure.Failed)
            Result.success(transfer(account))
        } catch (error: UploadException) {
            Result.failure(error)
        } catch (error: JmapException.UploadTooLarge) {
            Result.failure(UploadException(UploadFailure.TooLarge, error))
        } catch (error: JmapException.ResponseTooLarge) {
            Result.failure(UploadException(UploadFailure.TooLarge, error))
        } catch (error: JmapException) {
            Result.failure(UploadException(UploadFailure.Failed, error))
        } catch (error: LoginStoreException) {
            Result.failure(UploadException(UploadFailure.Failed, error))
        }
}
