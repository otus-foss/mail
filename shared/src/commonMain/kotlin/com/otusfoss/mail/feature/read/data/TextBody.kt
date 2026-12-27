package com.otusfoss.mail.feature.read.data

import com.otusfoss.mail.core.codes.domain.CodeMail
import com.otusfoss.mail.core.codes.domain.findSignInCode
import com.otusfoss.mail.core.dates.data.writtenBody
import com.otusfoss.mail.core.mail.EmailObject
import com.otusfoss.mail.core.messages.data.htmlBeside
import com.otusfoss.mail.core.messages.data.textBodyValues
import com.otusfoss.mail.core.messages.data.toMessageHtml
import com.otusfoss.mail.core.messages.domain.MailSender
import com.otusfoss.mail.core.messages.domain.MessageContent
import com.otusfoss.mail.core.messages.domain.MessageHtml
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
    val htmlText = htmlBeside(html, onLink)
    val sources = listOfNotNull(shown, htmlText)
    // A blank alternative gives way to the one that has something to show.
    val words = shown.ifBlank { htmlText?.displayText().orEmpty() }
    val page = html?.takeUnless { shown.isNotBlank() && htmlText?.isBlank() == true && !it.drawsSomething() }
    return MessageContent(
        text = words,
        truncated =
            values.drop(maxOf(lastText, 0)).any { it.isTruncated } ||
                (words != shown && html?.truncated == true),
        html = page,
        attachments = files(page?.html),
        forwardFiles = forwardFiles(page?.html),
        unsubscribe = unsubscribe(),
        deliveredTo = deliveredAddresses,
        listName = listName(listId),
        // A code is read from what the sender wrote, without the mail it quotes, as dates are.
        signInCode =
            findSignInCode(
                CodeMail(subject.orEmpty(), writtenBody(forwarding = false).texts, fromList = listId != null),
            ),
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

/** Whether a page without words still shows an image or another thing. */
private fun MessageHtml.drawsSomething(): Boolean = DRAWN.containsMatchIn(html)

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
private val DRAWN =
    Regex("""<(?:img|svg|video|audio|object|embed|canvas)\b|url\(|\sbackground=""", RegexOption.IGNORE_CASE)
