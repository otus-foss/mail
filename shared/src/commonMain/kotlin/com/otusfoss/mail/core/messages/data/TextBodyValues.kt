package com.otusfoss.mail.core.messages.data

import com.otusfoss.mail.core.mail.EmailBodyPart
import com.otusfoss.mail.core.mail.EmailBodyValue
import com.otusfoss.mail.core.mail.EmailObject

/**
 * The value of each [EmailObject.textBody] part the server sent, HTML as readable text, which
 * [onLink] gets the links of. The text body holds the HTML part when a message has no plain
 * alternative (RFC 8621, section 4.1.4).
 */
internal fun EmailObject.textBodyValues(onLink: ((String, String) -> Unit)? = null): List<EmailBodyValue> =
    readable(textBody) { it.htmlToText(onLink) }

/** As [textBodyValues], of what an open message shows: the [EmailObject.htmlBody], its quotes marked. */
internal fun EmailObject.htmlBodyValues(): List<EmailBodyValue> =
    readable(htmlBody) { it.htmlToText(markQuotes = true) }

private fun EmailObject.readable(
    parts: List<EmailBodyPart>?,
    asText: (String) -> String,
): List<EmailBodyValue> =
    parts.orEmpty().mapNotNull { part ->
        val value = bodyValues[part.partId] ?: return@mapNotNull null
        if (part.isHtml) value.copy(value = asText(value.value)) else value
    }
