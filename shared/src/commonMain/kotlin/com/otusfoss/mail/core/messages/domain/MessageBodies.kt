package com.otusfoss.mail.core.messages.domain

import com.otusfoss.mail.core.codes.domain.SignInCode
import com.otusfoss.mail.core.tracking.domain.Shipment
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow

/**
 * A message's HTML body. [remoteContent] tells whether it refers to images, styles, or fonts on
 * other servers, which load only when the user asks. [truncated] when the server sent only its start.
 */
data class MessageHtml(
    val html: String,
    val remoteContent: Boolean,
    val truncated: Boolean = false,
)

/**
 * An open message's full body. [text] is what the reader sees, so HTML read as text when the message
 * has a page; [truncated] when the server sent only its start. [html] is null for plain mail.
 * [attachments] are its files, without the images its HTML shows inline, and [forwardFiles] is what
 * a forward attaches. [unsubscribe] is set for mail from a list that can be left, and [listName]
 * names that list when its header does. [signInCode] is the one-time code the message gives, if any.
 * [deliveredTo] holds the addresses the mail was delivered to, from `Delivered-To` and `X-Original-To`.
 */
data class MessageContent(
    val text: String,
    val truncated: Boolean,
    val html: MessageHtml?,
    val attachments: List<MailAttachment> = emptyList(),
    val forwardFiles: List<MailAttachment> = attachments,
    val unsubscribe: Unsubscribe? = null,
    val listName: String? = null,
    val signInCode: SignInCode? = null,
    val shipment: Shipment? = null,
    val deliveredTo: List<String> = emptyList(),
)

/** Loads the full body of an open message, since the list loads only previews. */
interface MessageBodies {
    /**
     * The message's body as soon as it is read, then again with the images its HTML shows inline
     * once they download. A single null when the server could not be reached.
     */
    fun content(message: MailMessage): Flow<MessageContent?>

    /**
     * Reports tracking once this email is cached by an open or prefetch. Never downloads mail or images.
     * The caller excludes Junk using the current folder roles, which the body cache does not store.
     */
    fun cachedShipment(message: MailMessage): Flow<Shipment?> = emptyFlow()

    /**
     * Brings the bodies of the first of [messages] to the device ahead of their opening, so a
     * listed message opens without a download. It skips bodies the device has and large ones, and
     * a failure only leaves a body to load when it opens.
     */
    suspend fun prefetch(messages: List<MailMessage>) {}
}

/**
 * This message with its full text from [content], so a reply or forward quotes all of it. Without
 * content it keeps the preview it has, still marked as cut short. With an empty text and no page it
 * keeps the preview too, as all there is to read. A page without words quotes nothing, since a
 * preview may hold text that the page does not show.
 */
fun MailMessage.withContent(content: MessageContent?): MailMessage =
    when {
        content == null -> this
        content.text.isBlank() && content.html == null -> copy(bodyTruncated = content.truncated)
        else -> copy(body = content.text, bodyTruncated = content.truncated)
    }
