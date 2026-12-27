package com.otusfoss.mail.core.dates.data

import com.otusfoss.mail.core.mail.EmailObject
import com.otusfoss.mail.core.messages.data.htmlDocument
import com.otusfoss.mail.core.messages.data.htmlToText
import com.otusfoss.mail.core.messages.data.isHtml
import com.otusfoss.mail.core.messages.data.textBodyValues
import com.otusfoss.mail.core.messages.domain.displayText
import com.otusfoss.mail.core.messages.domain.notificationSubject
import com.otusfoss.mail.core.messages.domain.quotes.OwnMarkup
import com.otusfoss.mail.core.messages.domain.quotes.ownMarkup
import com.otusfoss.mail.core.messages.domain.quotes.ownText
import com.otusfoss.mail.core.text.unwrapped

/**
 * What a mail's sender wrote, without the mail it quotes: the plain parts, the HTML [shown] as
 * text, and the [markup] whose data may be read, which is [cut] when the mail holds more than is read.
 */
internal class WrittenBody(
    private val plain: String,
    private val shown: String?,
    val markup: String?,
    val cut: Boolean = false,
) {
    /** The texts with their lines as they are. */
    val texts: List<String> = listOfNotNull(plain, shown).filter { it.isNotBlank() }

    /** What stands on screen, which is all a code is read from: the HTML where it has words. */
    val seen: List<String> = listOf(shown?.takeIf { it.isNotBlank() } ?: plain).filter { it.isNotBlank() }

    /** The [texts] with broken sentences whole again. Only the plain text was wrapped to a width. */
    fun paragraphs(): List<String> =
        listOfNotNull(plain.unwrapped(), shown?.unwrapped(byWidth = false)).filter { it.isNotBlank() }
}

/**
 * [forwarding] keeps what the mail quotes, since that is what a forward is read for. Each part is cut
 * before it is read, so a huge one costs no more than a long one.
 */
internal fun EmailObject.writtenBody(forwarding: Boolean): WrittenBody {
    val plain =
        copy(textBody = textBody.orEmpty().filterNot { it.isHtml })
            .textBodyValues()
            .joinToString("\n") { it.value }
            .cutAtLine(MAX_TEXT)
            .displayText()
    val document = htmlDocument(most = MAX_MARKUP)
    val html = document?.cutBetweenTags(MAX_MARKUP)
    val cut = html != document
    if (forwarding) return WrittenBody(plain, html?.shownText(), html, cut)
    val own = html?.let { ownMarkup(it).orLayout(it, subject.orEmpty()) }
    val plainOwn = ownText(plain)
    val shownOwn = own?.let { ownText(it.markup.shownText()) }
    // A quote cut from a text but not found in the markup may still stand there, with its booking.
    val quoteLeft = shownOwn?.headed == true || ((plainOwn.headed || plainOwn.marked) && own?.quoted == false)
    return WrittenBody(plainOwn.text, shownOwn?.text, markup = own?.markup.takeUnless { quoteLeft }, cut)
}

/**
 * Some bills are indented with a `blockquote` from top to bottom. That is the sender's own layout,
 * and no quote, only when the mail answers none, nothing in it announces one and hardly a word stands
 * outside. In any doubt the quote stays cut.
 */
private fun OwnMarkup.orLayout(
    html: String,
    subject: String,
): OwnMarkup {
    val layout =
        quoted &&
            subject.notificationSubject(allowForwards = false) != null &&
            !QUOTE_SIGNS.containsMatchIn(html) &&
            markup.shownText().length <= MAX_OUTSIDE_A_LAYOUT
    return if (layout) OwnMarkup(html, quoted = false) else this
}

private fun String.shownText(): String = htmlToText(markCells = true).cutAtLine(MAX_TEXT).displayText()

/** This text, or its first [most] characters up to the last line that fits. */
private fun String.cutAtLine(most: Int): String =
    if (length <= most) this else take(most).let { it.substringBeforeLast('\n', it) }

/** As [cutAtLine], and without a tag the cut left open, which would be read as text. */
private fun String.cutBetweenTags(most: Int): String {
    if (length <= most) return this
    val part = cutAtLine(most)
    val open = part.lastIndexOf('<')
    return if (open > part.lastIndexOf('>')) part.substring(0, open) else part
}

/** A greeting and a line of thanks. */
private const val MAX_OUTSIDE_A_LAYOUT = 60

/** What mail programs and writers put around a quote. */
private val QUOTE_SIGNS =
    Regex(
        """type=["']?cite|_quote|yahoo_quoted|cite=|cite-prefix|wrote ?:|schrieb|a écrit|ha scritto|""" +
            """original message|urspr(?:ü|&uuml;)ngliche nachricht|message d'origine|messaggio originale|""" +
            """>\s{0,9}(?:from|von|de|da) ?:""",
        RegexOption.IGNORE_CASE,
    )

/** As much text as the finder reads of a mail. */
private const val MAX_TEXT = 128_000

/** As much markup as `schemaItems` reads, so that no booking is lost to the cut. */
private const val MAX_MARKUP = 200_000
