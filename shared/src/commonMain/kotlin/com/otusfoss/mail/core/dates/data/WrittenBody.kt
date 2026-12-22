package com.otusfoss.mail.core.dates.data

import com.otusfoss.mail.core.mail.EmailObject
import com.otusfoss.mail.core.messages.data.htmlToText
import com.otusfoss.mail.core.messages.data.isHtml
import com.otusfoss.mail.core.messages.data.textBodyValues
import com.otusfoss.mail.core.messages.data.toMessageHtml
import com.otusfoss.mail.core.messages.domain.displayText
import com.otusfoss.mail.core.messages.domain.quotes.splitHtmlQuote
import com.otusfoss.mail.core.messages.domain.quotes.splitPlainQuote

/**
 * What a mail's sender wrote, without the mail it quotes: the [texts], which are the plain parts and
 * the [html] read as text, and that HTML for the data in its markup.
 */
internal class WrittenBody(
    val texts: List<String>,
    val html: String?,
)

internal fun EmailObject.writtenBody(): WrittenBody {
    val plain =
        copy(textBody = textBody.orEmpty().filterNot { it.isHtml })
            .textBodyValues()
            .joinToString("\n") { it.value }
    val html = toMessageHtml()?.html?.let { splitHtmlQuote(it)?.main ?: it }
    val texts = listOfNotNull(plain, html?.htmlToText()).map { it.withoutQuote() }
    return WrittenBody(texts.filter { it.isNotBlank() }, html)
}

/** The text above a quote, and without the `>` lines of a reply written between them. */
private fun String.withoutQuote(): String {
    val shown = displayText()
    return (splitPlainQuote(shown)?.body ?: shown)
        .lines()
        .filterNot { it.trimStart().startsWith('>') }
        .joinToString("\n")
}
