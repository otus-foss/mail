package com.otusfoss.mail.app

import com.otusfoss.mail.core.files.StoredFile
import com.otusfoss.mail.core.messages.domain.MailAttachment
import com.otusfoss.mail.core.messages.domain.MailMessage
import com.otusfoss.mail.feature.read.domain.OfflineAttachments

/**
 * These attachments, with each download of a file to open or save, such as a ticket, counted as
 * something the user waits for.
 */
internal fun OfflineAttachments.watched(foreground: Foreground): OfflineAttachments {
    val attachments = this
    return object : OfflineAttachments by attachments {
        override suspend fun fetch(
            message: MailMessage,
            file: MailAttachment,
            progress: (Long) -> Unit,
        ): StoredFile? = foreground.during { attachments.fetch(message, file, progress) }
    }
}
