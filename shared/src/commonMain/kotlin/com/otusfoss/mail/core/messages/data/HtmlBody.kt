package com.otusfoss.mail.core.messages.data

import com.otusfoss.mail.core.mail.EmailObject
import com.otusfoss.mail.core.messages.domain.MessageHtml
import com.otusfoss.mail.core.text.escapeHtml

/**
 * The [EmailObject.htmlBody] parts as one HTML document, or null when none of them is HTML, since
 * the text body already shows a plain message. Plain parts between HTML parts keep their line
 * breaks. Parts without a value, such as inline images, are left out.
 */
internal fun EmailObject.toMessageHtml(): MessageHtml? {
    val values = htmlBody.orEmpty().mapNotNull { part -> part.partId?.let(bodyValues::get)?.let { part to it } }
    if (values.none { it.first.isHtml }) return null
    val html =
        values.joinToString("\n") { (part, value) ->
            if (part.isHtml) {
                value.value
            } else {
                "<div $PLAIN_PART>${value.value.escapeHtml()}</div>"
            }
        }
    return MessageHtml(html, REMOTE_RESOURCE.containsMatchIn(html), values.any { it.second.isTruncated })
}

/**
 * [html], this email's HTML body, read as text, with [onLink] getting its links; null without one,
 * and when the text body already is that HTML.
 */
internal fun EmailObject.htmlBeside(
    html: MessageHtml?,
    onLink: ((String, String) -> Unit)? = null,
): String? = html?.html?.takeUnless { textBody.orEmpty().any { it.isHtml } }?.htmlToText(onLink)

/** A plain part keeps its line breaks, and each of its paragraphs takes the direction of its first letter. */
private const val PLAIN_PART = "dir=\"auto\" style=\"white-space:pre-wrap;unicode-bidi:plaintext\""

/**
 * An address on another server that the page would load: an image, video poster, embedded object,
 * background, stylesheet, CSS import, or SVG image. A plain link does not count. An SVG tag is read
 * only up to the next `<`, so a body full of unclosed tags is not searched again from each one.
 * Each run of spaces has only one way to match, so a long run is not split and tried again.
 */
private val REMOTE_RESOURCE =
    Regex(
        listOf(
            """(?:\bsrc|srcset|background|\bposter|\bdata|xlink:href)\s*=\s*(?:["']\s*)?$REMOTE""",
            """<(?:image|use|feImage)\b[^<>]*\shref\s*=\s*(?:["']\s*)?$REMOTE""",
            """url\(\s*(?:["']\s*)?$REMOTE""",
            """@import\s*["']\s*$REMOTE""",
            """<link\b""",
        ).joinToString("|", prefix = "(?i)"),
    )

private const val REMOTE = """(?:https?:)?//"""
