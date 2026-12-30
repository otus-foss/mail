package com.otusfoss.mail.core.messages.domain.quotes

import com.otusfoss.mail.core.text.COMMENT_START
import com.otusfoss.mail.core.text.HIDDEN
import com.otusfoss.mail.core.text.VOID
import com.otusfoss.mail.core.text.commentEnd
import com.otusfoss.mail.core.text.endTagStart
import com.otusfoss.mail.core.text.htmlAttributes
import com.otusfoss.mail.core.text.opensTag
import com.otusfoss.mail.core.text.tagEnd

/** A mail's [markup] without what it quotes, and whether it [quoted] anything. */
internal class OwnMarkup(
    val markup: String,
    val quoted: Boolean,
)

/**
 * [html] without its quotes, for a reader that must not take a quoted date or booking for the
 * sender's own. The Read view's fold leaves a quote standing when in doubt; this cuts it instead.
 * Every blockquote goes, as do the blocks Gmail and Yahoo quote in and everything from an Outlook
 * header on, also when nothing stands above them or answers stand between them.
 */
internal fun ownMarkup(html: String): OwnMarkup {
    val unquoted = withoutQuoteElements(html)
    val header = outlookStart(unquoted) { opensQuoteHeader(divLines(unquoted, it).asSequence()) }
    val markup = header?.let(unquoted::take) ?: unquoted
    return OwnMarkup(markup, quoted = markup != html)
}

/** A start or end tag of the element [name]. */
private class ElementTag(
    val name: String,
    val start: Int,
    val end: Int,
    val closing: Boolean,
)

/** [html] with a line break where each quote element stood. One left open takes the rest with it. */
private fun withoutQuoteElements(html: String): String =
    buildString {
        var kept = 0
        var quote: String? = null
        var depth = 0
        elementTags(html).forEach { tag ->
            if (quote == null && tag.opensQuote(html)) {
                appendRange(html, kept, tag.start)
                quote = tag.name
            }
            if (tag.name == quote) {
                depth += if (tag.closing) -1 else 1
                if (depth == 0) {
                    append("<br>")
                    kept = tag.end
                    quote = null
                }
            }
        }
        if (quote == null) append(html.substring(kept))
    }

private fun ElementTag.opensQuote(html: String): Boolean =
    !closing && name !in VOID && (name == "blockquote" || hasQuoteClass(html.substring(start + 1 + name.length, end)))

private fun hasQuoteClass(attributes: String): Boolean =
    htmlAttributes(attributes).any { (name, value) ->
        name == "class" && value.split(' ', '\t', '\n', '\r').any { it.lowercase() in QUOTE_CLASSES }
    }

/** Every tag of [html] in order, without those in comments and in elements that hold no markup. */
private fun elementTags(html: String): Sequence<ElementTag> =
    sequence {
        var start = html.indexOf('<')
        while (start >= 0) {
            val next =
                when {
                    html.startsWith(COMMENT_START, start) -> {
                        html.commentEnd(start)
                    }

                    !html.opensTag(start + 1) -> {
                        start + 1
                    }

                    else -> {
                        val tag = html.elementTagAt(start)
                        yield(tag)
                        html.after(tag)
                    }
                }
            start = html.indexOf('<', next)
        }
    }

private fun String.elementTagAt(start: Int): ElementTag {
    val closing = this[start + 1] == '/'
    val nameStart = start + if (closing) 2 else 1
    val nameEnd = (nameStart until length).firstOrNull { !this[it].isLetterOrDigit() } ?: length
    return ElementTag(substring(nameStart, nameEnd).lowercase(), start, tagEnd(nameEnd), closing)
}

/** Where the markup goes on after [tag]: past the content of an element that holds no markup. */
private fun String.after(tag: ElementTag): Int {
    if (tag.closing || tag.name !in HIDDEN) return tag.end
    return endTagStart(tag.end, tag.name).let { if (it < 0) length else it }
}

/** The classes Gmail and Yahoo give the block they quote in. */
private val QUOTE_CLASSES = setOf("gmail_quote", "yahoo_quoted")
