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
import com.otusfoss.mail.core.newsletters.data.listName
import com.otusfoss.mail.core.newsletters.data.unsubscribe
import com.otusfoss.mail.core.tracking.domain.Parcel
import com.otusfoss.mail.core.tracking.domain.findShipment
import com.otusfoss.mail.core.tracking.domain.knownShipper
import com.otusfoss.mail.core.tracking.domain.trackingButton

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
    val buttons = mutableListOf<Parcel>()
    val onLink = if (sender?.knownShipper == true) buttons::readTrackingButton else null
    val values = textBodyValues(onLink)
    val lastText = values.indexOfLast { it.value.isNotBlank() }
    val text =
        values.withIndex().joinToString("\n") { (index, part) ->
            if (part.isTruncated && index < lastText) "${part.value}\n$GAP_NOTE" else part.value
        }
    val html = toMessageHtml()
    val shown = text.displayText()
    val htmlText = html?.html?.takeUnless { textBody.orEmpty().any { it.isHtml } }?.htmlToText(onLink)
    val sources = listOfNotNull(shown, htmlText)
    return MessageContent(
        text = shown,
        truncated = values.drop(maxOf(lastText, 0)).any { it.isTruncated },
        html = html,
        attachments = files(html?.html),
        forwardFiles = forwardFiles(html?.html),
        unsubscribe = unsubscribe(),
        listName = listName(listId),
        signInCode = findSignInCode(CodeMail(subject.orEmpty(), sources, fromList = listId != null)),
        shipment =
            sender?.takeIf { it.isVerified }?.let { verified ->
                val cut = values.any { it.isTruncated }
                if (cut && values.size > MAX_TRACKING_PARTS) return@let null
                val parcels = html?.html?.let(::parcelMarkup).orEmpty() + buttons
                // Keep cut parts separate so the gap note cannot make a partial number look complete.
                val parts = if (cut) values.map { it.value.displayText() } + listOfNotNull(htmlText) else sources
                findShipment(
                    verified,
                    subject.orEmpty(),
                    parts,
                    parcels,
                    preview = cut || html?.truncated == true,
                    trackForwards = trackForwards,
                )
            },
    )
}

/**
 * The value of each [EmailObject.textBody] part the server sent, HTML as readable text. The text
 * body holds the HTML part when a message has no plain alternative (RFC 8621, section 4.1.4).
 */
private fun EmailObject.textBodyValues(onLink: ((String, String) -> Unit)?): List<EmailBodyValue> =
    textBody.orEmpty().mapNotNull { part ->
        val value = bodyValues[part.partId] ?: return@mapNotNull null
        if (part.isHtml) value.copy(value = value.value.htmlToText(onLink)) else value
    }

private fun MutableList<Parcel>.readTrackingButton(
    address: String,
    label: String,
) {
    if (size >= MAX_PARCELS) return
    val parcel = trackingButton(address, label) ?: return
    add(parcel)
}

/** Marks where a cut-off part stops when more of the body follows it. */
private const val GAP_NOTE = "[Part of the message is missing here.]"
private const val MAX_TRACKING_PARTS = 16
