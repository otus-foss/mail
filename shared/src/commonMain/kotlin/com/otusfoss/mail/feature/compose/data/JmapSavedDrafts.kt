package com.otusfoss.mail.feature.compose.data

import com.otusfoss.core.jmap.GetMethod
import com.otusfoss.core.jmap.JmapConnections
import com.otusfoss.core.jmap.JmapIds
import com.otusfoss.mail.core.mail.EmailBodyPart
import com.otusfoss.mail.core.mail.EmailObject
import com.otusfoss.mail.core.mail.EmailType
import com.otusfoss.mail.core.mail.withMailAccount
import com.otusfoss.mail.core.messages.data.htmlDocument
import com.otusfoss.mail.core.messages.data.htmlToText
import com.otusfoss.mail.core.messages.data.isHtml
import com.otusfoss.mail.core.messages.data.toSender
import com.otusfoss.mail.core.messages.domain.AttachmentBlob
import com.otusfoss.mail.core.messages.domain.Draft
import com.otusfoss.mail.core.messages.domain.DraftAttachment
import com.otusfoss.mail.core.messages.domain.Signature
import com.otusfoss.mail.feature.compose.domain.SavedDrafts
import com.otusfoss.mail.feature.compose.domain.SavedText
import com.otusfoss.mail.feature.compose.domain.savedHtmlBody
import com.otusfoss.mail.feature.compose.domain.savedHtmlSignature
import com.otusfoss.mail.feature.compose.domain.savedParts
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonPrimitive

/**
 * Loads a saved draft from its Email (RFC 8621, section 4.2), with every body value whole, so a
 * save from Write never stores less than the copy had: the formatting, the full text, and each
 * file, inline images still inline.
 */
internal class JmapSavedDrafts(
    private val connections: JmapConnections,
) : SavedDrafts {
    override suspend fun load(
        accountId: String,
        emailId: String,
        whole: Boolean,
    ): Draft? =
        connections.withMailAccount(accountId) { account ->
            account.connection
                .call(GetMethod(EmailType, account.id, JmapIds.Of(listOf(emailId)), PROPERTIES, ARGUMENTS))
                .list
                .firstOrNull()
                ?.toDraft(accountId, whole)
        }
}

/**
 * The draft this saved Email holds, [whole] or split for Write, which adds the identity's signature.
 * A split draft keeps the signature it was saved with, so Write knows to sign it again; a text-only
 * signature comes back with the HTML `Draft.htmlContent` made of it. Only HTML
 * that Write marked can be split; other HTML stays whole, so nothing of it is lost. Images only the
 * cut-off signature showed go with it rather than with the draft's files.
 */
internal fun EmailObject.toDraft(
    accountId: String,
    whole: Boolean,
): Draft {
    // Another app may split the body around a file, so every part of it counts.
    val fullHtml = htmlDocument().orEmpty()
    val text =
        textBody
            .orEmpty()
            .filterNot { it.isHtml }
            .joinToString("\n") { bodyValues[it.partId]?.value.orEmpty() }
            .ifEmpty { fullHtml.htmlToText() }
    val cut = fullHtml.savedHtmlBody()
    val split = !whole && (fullHtml.isEmpty() || cut != null)
    val html = if (split) cut.orEmpty() else fullHtml
    val signatureHtml = if (split) fullHtml.savedHtmlSignature() else ""
    val parts = if (split) text.savedParts() else SavedText(text)
    val files =
        (htmlBody.orEmpty() + attachments.orEmpty())
            .filter { it.blobId != null && !it.isBody }
            // A server may name a blob by its content, so two files can share one.
            .distinctBy { Triple(it.blobId, it.cid, it.name) }
    val inBody = files.filter { it.shows(html) }
    return Draft(
        accountId = accountId,
        from = from?.firstOrNull()?.toSender(accountId),
        to = to.orEmpty().map { it.toSender(accountId) },
        cc = cc.orEmpty().map { it.toSender(accountId) },
        bcc = bcc.orEmpty().map { it.toSender(accountId) },
        subject = subject.orEmpty(),
        body = parts.body,
        html = html.renamed(inBody) { it.draftId },
        quote = parts.quote,
        signature = files.signature(signatureHtml, parts.signature, accountId, inBody),
        references = references.orEmpty(),
        inReplyTo = references.orEmpty().takeLast(1),
        emailId = id,
        attachments =
            files
                .filterNot { it.shows(fullHtml) && !it.shows(html) }
                .map { it.draftFile(accountId, inline = it.shows(html)) }
                .distinctBy { it.id to it.name }
                .numbered(),
    )
}

/** These files, each with an id of its own, which the files of one blob would otherwise share. */
private fun List<DraftAttachment>.numbered(): List<DraftAttachment> =
    mapIndexed { at, file -> if (take(at).none { it.id == file.id }) file else file.copy(id = "${file.id}-$at") }

/**
 * The saved signature of [html] and [text] with those of these parts it shows. An image that is also
 * [inBody] keeps the name it has there, so a save stores it once.
 */
private fun List<EmailBodyPart>.signature(
    html: String,
    text: String,
    accountId: String,
    inBody: List<EmailBodyPart>,
): Signature {
    val bodyIds = inBody.associate { it.blobId to it.draftId }
    val idOf = { part: EmailBodyPart -> bodyIds[part.blobId] ?: part.draftId }
    val shown = filter { it.shows(html) }
    val images = shown.map { it.draftFile(accountId, inline = true).copy(id = idOf(it)) }
    return Signature(html.renamed(shown, idOf), text, images.distinctBy { it.id })
}

/** This HTML with the `cid:` of each of [parts] made from its draft id, [idOf], as `DraftAttachment.cid` is. */
private fun String.renamed(
    parts: List<EmailBodyPart>,
    idOf: (EmailBodyPart) -> String,
): String = parts.fold(this) { html, part -> html.replace("cid:${part.cid}", "cid:${idOf(part)}@otus.mail") }

/** Whether [html] shows this part by its `cid`, as an inline image. */
private fun EmailBodyPart.shows(html: String): Boolean = cid != null && "cid:$cid" in html

/** A part of the body itself, its text or HTML. An attached text file has a name or says it is attached. */
private val EmailBodyPart.isBody: Boolean
    get() =
        (type.equals("text/plain", ignoreCase = true) || isHtml) &&
            name == null &&
            !disposition.equals("attachment", ignoreCase = true)

/** The file's draft id, which its `cid` is made from; Write's own inline images keep theirs. */
private val EmailBodyPart.draftId: String
    get() = cid?.removeSuffix("@otus.mail")?.takeIf { it != cid } ?: blobId.orEmpty()

private fun EmailBodyPart.draftFile(
    accountId: String,
    inline: Boolean,
): DraftAttachment =
    DraftAttachment(
        id = draftId,
        name = name.orEmpty(),
        type = type.orEmpty(),
        size = size,
        blob = AttachmentBlob(accountId, blobId.orEmpty()),
        inline = inline,
    )

private val PROPERTIES =
    listOf(
        "id",
        "from",
        "to",
        "cc",
        "bcc",
        "subject",
        "references",
        // Not read here, but every Email decodes with it.
        "receivedAt",
        "textBody",
        "htmlBody",
        "attachments",
        "bodyValues",
    )

/** Every body value whole: no `maxBodyValueBytes`, so none comes back truncated. */
private val ARGUMENTS =
    mapOf(
        "bodyProperties" to
            JsonArray(listOf("partId", "type", "blobId", "size", "name", "cid", "disposition").map(::JsonPrimitive)),
        "fetchAllBodyValues" to JsonPrimitive(true),
    )
