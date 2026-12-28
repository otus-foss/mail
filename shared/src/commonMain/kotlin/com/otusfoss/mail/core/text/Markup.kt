package com.otusfoss.mail.core.text

import com.otusfoss.core.designsystem.mail.read.html.shownHtml

/*
 * How markup from a mail is walked. Each step reads on from where the last one stopped, so hostile
 * markup costs no more than its length.
 */

internal const val COMMENT_START = "<!--"
internal const val COMMENT_END = "-->"

/** Elements that never have content, so hiding one hides nothing after it. */
internal val VOID = setOf("area", "br", "col", "embed", "hr", "img", "input", "link", "meta", "source", "track", "wbr")

/** Elements whose content a browser never shows as text. */
internal val HIDDEN = setOf("script", "style", "template", "title")

/** This markup without what its reader does not see, by the one rule that Core keeps for it. */
internal fun String.seenByReader(): String = shownHtml(this)

/** Whether a tag starts after a `<` at [index]; otherwise the `<` is text, as in `a < b`. */
internal fun String.opensTag(index: Int): Boolean =
    getOrNull(index)?.let { it in 'a'..'z' || it in 'A'..'Z' || it in "/!?" } == true

/** The index after the `>` that closes a tag, skipping quoted attribute values; the end when none does. */
internal fun String.tagEnd(from: Int): Int {
    var quote: Char? = null
    var valueStarts = false
    for (index in from until length) {
        val char = this[index]
        if (quote != null) {
            if (char == quote) quote = null
        } else if (char == '>') {
            return index + 1
        } else if (valueStarts && (char == '"' || char == '\'')) {
            quote = char
        }
        valueStarts = quote == null && (char == '=' || (valueStarts && char.isWhitespace()))
    }
    return length
}

/** Where the first end tag of [name] from [from] starts, or -1 when none comes. */
internal fun String.endTagStart(
    from: Int,
    name: String,
): Int {
    val endTag = "</$name"
    var index = indexOf(endTag, from, ignoreCase = true)
    // `</styles>` does not end a style element; a space, `/`, `>`, or the end must follow the name.
    while (index >= 0 && getOrNull(index + endTag.length)?.let { it.isWhitespace() || it in "/>" } == false) {
        index = indexOf(endTag, index + 1, ignoreCase = true)
    }
    return index
}

/** The index after the comment at [start], which `-->` closes, also as in `<!-->`; the end when none does. */
internal fun String.commentEnd(start: Int): Int =
    indexOf(COMMENT_END, start + 2).let { if (it < 0) length else it + COMMENT_END.length }

internal fun htmlAttributes(attributes: String): Sequence<Pair<String, String>> =
    ATTRIBUTE.findAll(attributes).map { attribute ->
        val name = attribute.groupValues[1].lowercase()
        val value =
            attribute.groupValues
                .drop(2)
                .firstOrNull { it.isNotEmpty() }
                .orEmpty()
        name to value
    }

/** An attribute: its name, then its value in double quotes, single quotes, or none. */
private val ATTRIBUTE = Regex("""([^\s"'=/>]+)(?:\s*=\s*(?:"([^"]*)"|'([^']*)'|([^\s"'>]+)))?""")
