package com.otusfoss.mail.feature.read.data

import com.otusfoss.mail.core.mail.EmailBodyPart
import com.otusfoss.mail.core.mail.EmailObject
import com.otusfoss.mail.core.messages.domain.MailAttachment
import com.otusfoss.mail.core.messages.domain.displayLine

/**
 * The message's files: its `attachments` (RFC 8621, section 4.1.4) without the images [html]
 * shows by `cid:`, since those render in the body. Parts the server cannot download are left out.
 */
internal fun EmailObject.files(html: String?): List<MailAttachment> {
    val shown = cidReferences(html)
    return attachments
        .orEmpty()
        .filterNot { it.cid?.lowercase() in shown }
        .mapNotNull { part -> part.blobId?.let { part.toAttachment(it) } }
}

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
        ?.let { CID_URI.findAll(it).map { match -> match.groupValues[1].lowercase() }.toSet() }
        .orEmpty()

private fun EmailBodyPart.toAttachment(blobId: String) =
    MailAttachment(
        name = name.orEmpty().displayLine().ifBlank { "Attachment" },
        type = type ?: GENERIC_TYPE,
        size = size,
        blobId = blobId,
    )

/** A `cid:` URI up to the quote, space, or bracket that ends the attribute or CSS value holding it. */
internal val CID_URI = Regex("""cid:([^"'\s)>]+)""", RegexOption.IGNORE_CASE)

private const val GENERIC_TYPE = "application/octet-stream"
