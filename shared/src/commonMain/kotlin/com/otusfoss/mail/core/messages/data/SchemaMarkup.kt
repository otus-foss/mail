package com.otusfoss.mail.core.messages.data

import com.otusfoss.mail.core.text.COMMENT_START
import com.otusfoss.mail.core.text.HIDDEN
import com.otusfoss.mail.core.text.commentEnd
import com.otusfoss.mail.core.text.endTagStart
import com.otusfoss.mail.core.text.htmlAttributes
import com.otusfoss.mail.core.text.opensTag
import com.otusfoss.mail.core.text.tagEnd
import kotlinx.serialization.json.JsonObject

/**
 * The schema.org items a mail holds, from its JSON-LD scripts and its microdata, in one form. Each
 * item is a JSON object whose `@type` is a plain name such as `FlightReservation`, or an array of
 * them. A microdata property that stands twice is an array, and nested items nest.
 *
 * Mail is hostile input. The reader looks at the first [MARKUP_LIMIT] characters once, returns at
 * most [MAX_ITEMS] items, drops a script or an item nested too deep, and never throws. An item still
 * open where [html] ends is dropped too when the caller [cut] it there.
 */
internal fun schemaItems(
    html: String,
    cut: Boolean = false,
): List<JsonObject> = SchemaReader(html.take(MARKUP_LIMIT), cut || html.length > MARKUP_LIMIT).read()

private class SchemaReader(
    private val html: String,
    private val cut: Boolean,
) {
    private val items = mutableListOf<JsonObject>()
    private val microdata = Microdata(html, items::add)

    fun read(): List<JsonObject> {
        var index = 0
        while (items.size < MAX_ITEMS) {
            val start = html.indexOf('<', index)
            if (start < 0) {
                // A cut body can end inside an item, before the property that calls its booking off.
                if (!cut) microdata.closeAll()
                break
            }
            index = markup(start)
        }
        return items.take(MAX_ITEMS)
    }

    private fun markup(start: Int): Int =
        when {
            html.startsWith(COMMENT_START, start) -> html.commentEnd(start)
            html.opensTag(start + 1) -> tag(start)
            else -> start + 1
        }

    private fun tag(start: Int): Int {
        val end = html.tagEnd(start + 1)
        if (html[end - 1] != '>') return html.length
        val closing = html[start + 1] == '/'
        val inside = html.substring(start + if (closing) 2 else 1, end - 1)
        val name = inside.takeWhile { !it.isWhitespace() && it != '/' }.lowercase()
        val attributes = inside.drop(name.length).trimEnd()
        when {
            closing -> microdata.close(name, at = start)

            // Doctypes and the conditional comments Outlook writes are not elements.
            name.startsWith('!') || name.startsWith('?') -> Unit

            name !in HIDDEN -> microdata.open(name, attributes, start, end)
        }
        return if (!closing && name in HIDDEN) rawElement(name, attributes, end) else end
    }

    /** Skips the content of an element that holds no markup, reading it when it is JSON-LD. */
    private fun rawElement(
        name: String,
        attributes: String,
        from: Int,
    ): Int {
        val close = html.endTagStart(from, name)
        if (close < 0) return html.length
        if (name == "script" && isJsonLd(attributes)) items.addAll(jsonLdItems(html.substring(from, close)))
        return html.tagEnd(close + "</".length + name.length)
    }
}

private fun isJsonLd(attributes: String): Boolean =
    htmlAttributes(attributes).any { (name, value) ->
        name == "type" &&
            value
                .decodeReferences()
                .substringBefore(';')
                .trim()
                .equals("application/ld+json", ignoreCase = true)
    }

private const val MARKUP_LIMIT = 200_000
internal const val MAX_ITEMS = 50
