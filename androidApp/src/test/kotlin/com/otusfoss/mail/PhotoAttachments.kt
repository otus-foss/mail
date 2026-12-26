package com.otusfoss.mail

import com.otusfoss.mail.core.files.StoredFile
import com.otusfoss.mail.core.messages.domain.MailAttachment
import com.otusfoss.mail.core.messages.domain.MailMessage
import com.otusfoss.mail.feature.read.domain.OfflineAttachments
import java.io.File

/** Gives every image file the picture of [photo] as its thumbnail, from a temporary file. */
class PhotoAttachments(
    private val photo: () -> ByteArray,
) : OfflineAttachments {
    private val stored by lazy {
        File.createTempFile("photo", null).apply {
            deleteOnExit()
            writeBytes(photo())
        }
    }

    override suspend fun fetch(
        message: MailMessage,
        file: MailAttachment,
        progress: (Long) -> Unit,
    ): StoredFile? = null

    override suspend fun fetchForThumbnail(
        message: MailMessage,
        file: MailAttachment,
    ): StoredFile? =
        StoredFile(stored.path, file.name, file.type, stored.length(), kept = false)
            .takeIf { file.type.startsWith("image/") }

    override suspend fun isKept(
        message: MailMessage,
        file: MailAttachment,
    ): Boolean = false

    override suspend fun keep(
        message: MailMessage,
        file: MailAttachment,
        progress: (Long) -> Unit,
    ): StoredFile? = null

    override suspend fun remove(
        message: MailMessage,
        file: MailAttachment,
    ): Boolean = false
}
