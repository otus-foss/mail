package com.otusfoss.mail.feature.read.presentation

import com.otusfoss.mail.core.files.StoredFile
import com.otusfoss.mail.core.messages.domain.MailAttachment
import com.otusfoss.mail.core.messages.domain.MailMessage
import com.otusfoss.mail.core.messages.presentation.AttachmentKindName
import com.otusfoss.mail.core.messages.presentation.drawable
import com.otusfoss.mail.core.messages.presentation.kind

/** A [file] of the mail's page [pageId] that the viewer shows, from its copy [stored] on the device. */
internal data class ViewedFile(
    val pageId: String,
    val file: MailAttachment,
    val stored: StoredFile,
) {
    /** What saved state keeps of the file: where it is, never its bytes. */
    fun saved(): List<Any> =
        listOf(
            pageId,
            file.name,
            file.type,
            file.size,
            file.blobId,
            stored.path,
            stored.name,
            stored.type,
            stored.size,
            stored.kept,
        )

    companion object {
        /** The file that [values], as [saved] gave them, stand for. */
        fun restore(values: List<Any?>): ViewedFile {
            val next = values.iterator()

            fun text() = next.next() as String
            val pageId = text()
            val file = MailAttachment(text(), text(), next.next() as Long, text())
            val stored = StoredFile(text(), text(), text(), next.next() as Long, next.next() as Boolean)
            return ViewedFile(pageId, file, stored)
        }
    }
}

/** Whether the app's own viewer can show this file: a PDF, or an image the app can draw. */
internal fun MailAttachment.viewable(): Boolean = kind() == AttachmentKindName.Pdf || drawable()

/** The message of [ReadState.pages] whose file this is, else [row], which is in the same account. */
internal fun ReadState.pageOf(
    viewed: ViewedFile,
    row: MailMessage,
): MailMessage = pages.firstOrNull { it.id == viewed.pageId } ?: row
