package com.otusfoss.mail.feature.read.data

import com.otusfoss.mail.core.codes.domain.CodeMail
import com.otusfoss.mail.core.codes.domain.findSignInCode
import com.otusfoss.mail.core.dates.data.writtenBody
import com.otusfoss.mail.core.mail.EmailBodyValue
import com.otusfoss.mail.core.mail.EmailObject
import com.otusfoss.mail.core.messages.data.GAP_NOTE
import com.otusfoss.mail.core.messages.data.htmlBeside
import com.otusfoss.mail.core.messages.data.htmlBodyValues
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
 * The open message's text and HTML bodies. A message with a page has the text that its HTML shows,
 * which a reply or forward quotes, never a plain alternative that the reader does not see. Another
 * has its plain text. The text loses hidden characters. A part cut off before another part's text
 * ends with [GAP_NOTE], so the gap shows where it is; a cut at the end sets
 * [MessageContent.truncated] instead. The files leave out the images the HTML shows, and the list
 * fields come from the message's list headers.
 */
internal fun EmailObject.toMessageContent(
    sender: MailSender? = null,
    trackForwards: Boolean = false,
): MessageContent {
    val buttons = mutableListOf<Parcel>()
    val onLink = if (sender?.knownShipper == true) buttons::readTrackingButton else null
    val values = textBodyValues(onLink)
    val html = toMessageHtml()
    val shown = values.joinedText().displayText()
    val htmlText = htmlBeside(html, onLink)
    val sources = listOfNotNull(shown, htmlText)
    // HTML that shows nothing gives way to a plain text that does.
    val page = html?.takeUnless { shown.isNotBlank() && htmlText?.isBlank() == true && !it.drawsSomething() }
    val read = if (page == null) values else htmlBodyValues()
    return MessageContent(
        text = if (page == null) shown else read.joinedText().displayText(),
        truncated = read.drop(maxOf(read.indexOfLast { it.value.isNotBlank() }, 0)).any { it.isTruncated },
        html = page,
        attachments = files(page?.html),
        forwardFiles = forwardFiles(page?.html),
        unsubscribe = unsubscribe(),
        deliveredTo = deliveredAddresses,
        listName = listName(listId),
        // A code is read from what the sender wrote, without the mail it quotes, as dates are.
        signInCode =
            findSignInCode(
                CodeMail(subject.orEmpty(), writtenBody(forwarding = false).seen, fromList = listId != null),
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

/** The values as one text, with [GAP_NOTE] where a part is cut off before more of them. */
private fun List<EmailBodyValue>.joinedText(): String {
    val lastText = indexOfLast { it.value.isNotBlank() }
    return withIndex().joinToString("\n") { (index, part) ->
        if (part.isTruncated && index < lastText) "${part.value}\n$GAP_NOTE" else part.value
    }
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

private const val MAX_TRACKING_PARTS = 16
private val DRAWN =
    Regex("""<(?:img|svg|video|audio|object|embed|canvas)\b|url\(|\sbackground=""", RegexOption.IGNORE_CASE)
