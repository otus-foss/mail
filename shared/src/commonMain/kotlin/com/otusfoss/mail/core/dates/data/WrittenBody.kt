package com.otusfoss.mail.core.dates.data

import com.otusfoss.mail.core.mail.EmailObject
import com.otusfoss.mail.core.messages.data.htmlToText
import com.otusfoss.mail.core.messages.data.isHtml
import com.otusfoss.mail.core.messages.data.textBodyValues
import com.otusfoss.mail.core.messages.data.toMessageHtml
import com.otusfoss.mail.core.messages.domain.displayText
import com.otusfoss.mail.core.messages.domain.quotes.ownMarkup
import com.otusfoss.mail.core.messages.domain.quotes.ownText

/**
 * What a mail's sender wrote, without the mail it quotes: the [texts], which are the plain parts
 * and the HTML read as text, and the [markup] whose data may be read.
 */
internal class WrittenBody(
    val texts: List<String>,
    val markup: String?,
)

/** [forwarding] keeps what the mail quotes, since that is what a forward is read for. */
internal fun EmailObject.writtenBody(forwarding: Boolean): WrittenBody {
    val plain =
        copy(textBody = textBody.orEmpty().filterNot { it.isHtml })
            .textBodyValues()
            .joinToString("\n") { it.value }
            .displayText()
    val html = toMessageHtml()?.html
    if (forwarding) return WrittenBody(listOfNotNull(plain, html?.shownText()).filter { it.isNotBlank() }, html)
    val own = html?.let(::ownMarkup)
    val plainOwn = ownText(plain)
    val shownOwn = own?.let { ownText(it.markup.shownText()) }
    // A quote cut from a text but not found in the markup may still stand there, with its booking.
    val quoteLeft = shownOwn?.headed == true || ((plainOwn.headed || plainOwn.marked) && own?.quoted == false)
    return WrittenBody(
        texts = listOfNotNull(plainOwn.text, shownOwn?.text).filter { it.isNotBlank() },
        markup = own?.markup.takeUnless { quoteLeft },
    )
}

private fun String.shownText(): String = htmlToText().displayText()
