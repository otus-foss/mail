package com.otusfoss.mail.feature.read.data

import com.otusfoss.core.jmap.JmapConnections
import com.otusfoss.core.jmap.JmapResume
import com.otusfoss.core.jmap.downloadStream
import com.otusfoss.core.jmap.jmapCallOr
import com.otusfoss.mail.core.files.GrowingFile
import com.otusfoss.mail.core.mail.mailAccount
import com.otusfoss.mail.core.messages.domain.MailAttachment
import com.otusfoss.mail.core.messages.domain.MailMessage

/**
 * Streams an attached file's blob from the download URL of the message's account (RFC 8620,
 * section 6.2), piece by piece, so its size is not limited by memory. Only a file whose size the
 * message gives can continue, since that size tells whether the server has the same bytes.
 */
class JmapAttachmentDownloads(
    private val connections: JmapConnections,
) : AttachmentStream {
    override suspend fun stream(
        message: MailMessage,
        file: MailAttachment,
        into: GrowingFile,
    ): Boolean =
        jmapCallOr(false) {
            val account = connections.mailAccount(message.location.accountId) ?: return@jmapCallOr false
            val resume = JmapResume(into.bytes, file.size, into::restart)
            account.connection.downloadStream(account.id, file.blobId, file.type, file.name, resume, into::append)
            true
        }
}
