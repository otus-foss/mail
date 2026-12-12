package com.otusfoss.mail.feature.read.data

import com.otusfoss.mail.core.codes.domain.CodeMail
import com.otusfoss.mail.core.codes.domain.findSignInCode
import com.otusfoss.mail.core.mail.EmailBodyValue
import com.otusfoss.mail.core.mail.EmailObject
import com.otusfoss.mail.core.messages.data.htmlToText
import com.otusfoss.mail.core.messages.data.isHtml
import com.otusfoss.mail.core.messages.domain.MailSender
import com.otusfoss.mail.core.messages.domain.MessageContent
import com.otusfoss.mail.core.messages.domain.displayText
import com.otusfoss.mail.core.messages.domain.isVerified
import com.otusfoss.mail.core.tracking.domain.findShipment

/**
 * The open message's text and HTML bodies. The text loses hidden characters, and an HTML-only body
 * becomes plain text. A part cut off before another part's text ends with [GAP_NOTE], so the gap
 * shows where it is; a cut at the end sets [MessageContent.truncated] instead. The files leave out
 * the images the HTML shows, and the list fields come from the message's list headers.
 */
internal fun EmailObject.toMessageContent(
    sender: MailSender? = null,
    trackForwards: Boolean = false,
): MessageContent {
    val values = textBodyValues()
    val lastText = values.indexOfLast { it.value.isNotBlank() }
    val text =
        values.withIndex().joinToString("\n") { (index, part) ->
            if (part.isTruncated && index < lastText) "${part.value}\n$GAP_NOTE" else part.value
        }
    val html = toMessageHtml()
    val shown = text.displayText()
    val htmlText = html?.html?.takeUnless { textBody.orEmpty().any { it.isHtml } }?.htmlToText()
    val sources = listOfNotNull(shown, htmlText)
    return MessageContent(
        text = shown,
        truncated = values.drop(maxOf(lastText, 0)).any { it.isTruncated },
        html = html,
        attachments = files(html?.html),
        unsubscribe = unsubscribe(),
        listName = listName(listId),
        signInCode = findSignInCode(CodeMail(subject.orEmpty(), sources, fromList = listId != null)),
        shipment =
            sender?.takeIf { it.isVerified }?.let {
                val parcels = html?.html?.let(::parcelMarkup).orEmpty()
                findShipment(it, subject.orEmpty(), sources, parcels, trackForwards = trackForwards)
            },
    )
}

/**
 * The value of each [EmailObject.textBody] part the server sent, HTML as readable text. The text
 * body holds the HTML part when a message has no plain alternative (RFC 8621, section 4.1.4).
 */
private fun EmailObject.textBodyValues(): List<EmailBodyValue> =
    textBody.orEmpty().mapNotNull { part ->
        part.partId?.let { bodyValues[it] }?.let { if (part.isHtml) it.copy(value = it.value.htmlToText()) else it }
    }

/** Marks where a cut-off part stops when more of the body follows it. */
private const val GAP_NOTE = "[Part of the message is missing here.]"
