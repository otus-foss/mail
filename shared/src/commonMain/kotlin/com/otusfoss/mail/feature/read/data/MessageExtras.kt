package com.otusfoss.mail.feature.read.data

import com.otusfoss.core.text.findAllWithOneMatcher
import com.otusfoss.mail.core.mail.EmailBodyPart
import com.otusfoss.mail.core.mail.EmailObject
import com.otusfoss.mail.core.messages.domain.MailAttachment
import com.otusfoss.mail.core.messages.domain.UNNAMED_FILE
import com.otusfoss.mail.core.messages.domain.displayLine

/**
 * The message's files: its [fileParts] without the images [html] shows by `cid:`, since those render
 * in the body. Parts the server cannot download are left out.
 */
internal fun EmailObject.files(html: String?): List<MailAttachment> {
    val shown = cidReferences(html)
    return fileParts()
        .filterNot { it.isImage && it.cid?.lowercase() in shown }
        .mapNotNull { part -> part.blobId?.let { part.toAttachment(it) } }
        .map { it.copy(name = it.name.ifBlank { UNNAMED_FILE }) }
}

/**
 * What a forward of the message attaches: every file, then the images its body shows, since a
 * forward quotes the text alone. A part without a name keeps none.
 */
internal fun EmailObject.forwardFiles(html: String?): List<MailAttachment> {
    val shown = cidReferences(html)
    return fileParts()
        .sortedBy { it.cid?.lowercase() in shown }
        .mapNotNull { part -> part.blobId?.let { part.toAttachment(it) } }
}

/**
 * The `attachments` (RFC 8621, section 4.1.4) and the images a mixed body shows between its text,
 * which the server leaves out of them and the page does not draw.
 */
private fun EmailObject.fileParts(): List<EmailBodyPart> =
    (attachments.orEmpty() + (textBody.orEmpty() + htmlBody.orEmpty()).filter { it.isMedia })
        .distinctBy { it.partId ?: it.blobId }

private val EmailBodyPart.isImage: Boolean
    get() = type?.startsWith("image/", ignoreCase = true) == true

/** Whether the part is an image, sound, or video, which a body may show between its text. */
private val EmailBodyPart.isMedia: Boolean
    get() = type?.substringBefore('/')?.lowercase() in MEDIA_TYPES

/** The `cid:` parts of [html] and its attachments that the HTML refers to, each once. */
internal fun EmailObject.inlineParts(html: String?): List<EmailBodyPart> {
    val shown = cidReferences(html)
    return (htmlBody.orEmpty() + attachments.orEmpty())
        .filter { it.blobId != null && it.cid?.lowercase() in shown }
        .distinctBy { it.cid?.lowercase() }
}

/** The lowercase Content-Ids [html] refers to as `cid:` URIs (RFC 2392). */
internal fun cidReferences(html: String?): Set<String> =
    html
        ?.let { CID_URI.findAllWithOneMatcher(it).map { match -> match.groupValues[1].lowercase() }.toSet() }
        .orEmpty()

private fun EmailBodyPart.toAttachment(blobId: String) =
    MailAttachment(
        name = name.orEmpty().displayLine(),
        type = type ?: GENERIC_TYPE,
        size = size,
        blobId = blobId,
    )

/** A `cid:` URI up to the quote, space, or bracket that ends the attribute or CSS value holding it. */
internal val CID_URI = Regex("""cid:([^"'\s)>]+)""", RegexOption.IGNORE_CASE)

private const val GENERIC_TYPE = "application/octet-stream"

private val MEDIA_TYPES = setOf("image", "audio", "video")
