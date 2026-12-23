package com.otusfoss.mail.feature.read.data

import com.otusfoss.core.avatar.isPublicHttpsUrl
import com.otusfoss.mail.core.mail.EmailBodyPart
import com.otusfoss.mail.core.mail.EmailObject
import com.otusfoss.mail.core.messages.domain.MailAttachment
import com.otusfoss.mail.core.messages.domain.UNNAMED_FILE
import com.otusfoss.mail.core.messages.domain.Unsubscribe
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
        .map { it.copy(name = it.name.ifBlank { UNNAMED_FILE }) }
}

/**
 * What a forward of the message attaches: every file, then the images its body shows, since a
 * forward quotes the text alone. Images a mixed body shows between its text, which RFC 8621 leaves
 * out of `attachments`, come too. A part without a name keeps none.
 */
internal fun EmailObject.forwardFiles(html: String?): List<MailAttachment> {
    val shown = cidReferences(html)
    val media = (textBody.orEmpty() + htmlBody.orEmpty()).filter { it.isMedia }
    return (attachments.orEmpty() + media)
        .distinctBy { it.partId ?: it.blobId }
        .sortedBy { it.cid?.lowercase() in shown }
        .mapNotNull { part -> part.blobId?.let { part.toAttachment(it) } }
}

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

/**
 * The unsubscribe routes from `List-Unsubscribe`. A `List-Unsubscribe-Post` field with the RFC 8058
 * pair marks a public HTTPS address as one-click; any other address only opens. Nothing here checks
 * the DKIM signature section 4 asks senders for: [OneClickPost] sends only on the user's tap, only
 * the fixed pair, and only to a public address.
 */
internal fun EmailObject.unsubscribe(): Unsubscribe? {
    val urls = listUnsubscribe.orEmpty().map { it.trim() }
    val https = urls.firstOrNull { it.startsWith("https://", ignoreCase = true) }
    val takesOneClick = listUnsubscribePost?.trim().equals(ONE_CLICK, ignoreCase = true)
    val found =
        Unsubscribe(
            web = https ?: urls.firstOrNull { it.startsWith("http://", ignoreCase = true) },
            mail = urls.firstOrNull { it.startsWith("mailto:", ignoreCase = true) },
            deliveredTo = deliveredAddresses,
            listId = listIdentifier(listId),
            oneClick = https != null && takesOneClick && isPublicHttpsUrl(https),
        )
    return found.takeIf { it.web != null || it.mail != null }
}

/** The list's name from a `List-Id` such as `"Weekly digest" <weekly.example.org>`; null when it has none. */
internal fun listName(listId: String?): String? =
    listId
        ?.substringBefore('<')
        ?.trim()
        ?.trim('"')
        ?.displayLine()
        ?.ifBlank { null }

/** The id inside a `List-Id`'s angle brackets (RFC 2919), such as `weekly.example.org`. */
internal fun listIdentifier(listId: String?): String? =
    listId
        ?.substringAfter('<', missingDelimiterValue = "")
        ?.substringBefore('>')
        ?.trim()
        ?.ifBlank { null }

/** The lowercase Content-Ids [html] refers to as `cid:` URIs (RFC 2392). */
internal fun cidReferences(html: String?): Set<String> =
    html
        ?.let { CID_URI.findAll(it).map { match -> match.groupValues[1].lowercase() }.toSet() }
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
