package com.otusfoss.mail.feature.read.data

import com.otusfoss.mail.core.files.GrowingFile
import com.otusfoss.mail.core.messages.domain.MailAttachment
import com.otusfoss.mail.core.messages.domain.MailMessage

fun interface AttachmentStream {
    /**
     * Fills [into] with [file]'s bytes in order, after the ones it has when the server can send the
     * rest, and else from the start. False when the server could not be reached or refused, also
     * after some pieces arrived. An exception from [into] ends the transfer and propagates.
     */
    suspend fun stream(
        message: MailMessage,
        file: MailAttachment,
        into: GrowingFile,
    ): Boolean
}
