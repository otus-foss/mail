package com.otusfoss.mail.core.messages.data

/**
 * Readable plain text from an HTML body part, which the app shows and quotes as text and never
 * renders. Drops what a browser does not show: comments, declarations, the content of script,
 * style, template, and title elements, which leaves nothing of the head, and elements a tag hides.
 * Blocks and `<br>` break lines, other tags go, and character references are decoded. It reads the markup once, so
 * malformed or cut-off markup costs no more than its length; a tag left open at the end is dropped.
 */
internal fun String.htmlToText(onLink: ((address: String, label: String) -> Unit)? = null): String {
    val text = PlainText(onLink)
    val elements = ElementEnds(this)
    var index = 0
    while (index < length) {
        val char = this[index]
        index =
            when {
                char == '<' && startsWith(COMMENT_START, index) -> commentEnd(index)
                char == '<' && opensTag(index + 1) -> tag(index, text, elements)
                char == '&' -> reference(index, text)
                else -> text.appendAt(char, index)
            }
    }
    return text.toString()
}

/** Whether a tag starts after a `<` at [index]; otherwise the `<` is text, as in `a < b`. */
internal fun String.opensTag(index: Int): Boolean =
    getOrNull(index)?.let { it in 'a'..'z' || it in 'A'..'Z' || it in "/!?" } == true

/**
 * Lays out the tag at [start] and returns where text resumes, after the content of an element a
 * browser never shows, or one the tag hides.
 */
private fun String.tag(
    start: Int,
    text: PlainText,
    elements: ElementEnds,
): Int {
    val closing = this[start + 1] == '/'
    val nameStart = if (closing) start + 2 else start + 1
    val nameEnd = (nameStart until length).firstOrNull { !this[it].isLetterOrDigit() } ?: length
    val name = substring(nameStart, nameEnd).lowercase()
    val end = tagEnd(nameEnd)
    val attributes = substring(nameEnd, maxOf(nameEnd, end - 1)).trimEnd()
    val hides = !closing && name !in VOID && !attributes.endsWith('/') && hidesElement(attributes)
    // A hidden element with no end tag to find keeps its content rather than taking the rest away.
    val hiddenEnd = if (hides) elements.after(end) else null
    if (hiddenEnd != null) return hiddenEnd
    text.tag(name, closing, attributes)
    return if (!closing && name in HIDDEN) hiddenContentEnd(end, name) else end
}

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

/** The index after the end tag of the hidden element [name] whose content starts at [from], or the end. */
internal fun String.hiddenContentEnd(
    from: Int,
    name: String,
): Int = endTagStart(from, name).let { if (it < 0) length else tagEnd(it + "</$name".length) }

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

/** Appends the character reference at [start], or `&` itself when there is none, and returns where text resumes. */
private fun String.reference(
    start: Int,
    text: PlainText,
): Int {
    val (decoded, end) = referenceAt(start) ?: ("&" to start + 1)
    decoded.forEach(text::append)
    return end
}

/**
 * Text as a browser lays it out: each run of whitespace is one space, no line starts or ends with
 * one, and breaks never leave more than one blank line.
 */
private class PlainText(
    private val onLink: ((String, String) -> Unit)?,
) {
    private val text = StringBuilder()
    private var space = false
    private var breaks = 0
    private var href: String? = null
    private var start = 0

    fun tag(
        name: String,
        closing: Boolean,
        attributes: String,
    ) {
        when (name) {
            "a" -> anchor(closing, attributes)
            "br" -> lineBreak()
            in PARAGRAPHS -> paragraph()
            in LINES -> line()
            in CELLS -> space()
        }
    }

    /** A closed link gets only its visible text, including nested formatting and decoded entities. */
    private fun anchor(
        closing: Boolean,
        attributes: String,
    ) {
        val report = onLink ?: return
        if (closing) {
            val address = href
            if (address != null && text.length > start) report(address, text.substring(start).trim())
            href = null
        } else {
            href = htmlAttributes(attributes).singleOrNull { it.first == "href" }?.second
            start = text.length
        }
    }

    fun append(char: Char) {
        if (char.isWhitespace()) {
            space()
        } else {
            if (space) text.append(' ')
            text.append(char)
            space = false
            breaks = 0
        }
    }

    fun appendAt(
        char: Char,
        index: Int,
    ): Int {
        append(char)
        return index + 1
    }

    /** A space before the next text, unless that text starts a line. */
    private fun space() {
        space = text.isNotEmpty() && breaks == 0
    }

    /** A `<br>`: one more line break, short of a second blank line. */
    private fun lineBreak() = breakTo(minOf(breaks + 1, 2))

    /** The edge of a block such as a list item: the next text starts a new line. */
    private fun line() = breakTo(1)

    /** The edge of a paragraph-like block: a blank line before the next text. */
    private fun paragraph() = breakTo(2)

    private fun breakTo(count: Int) {
        if (text.isEmpty()) return
        repeat(count - breaks) { text.append('\n') }
        breaks = maxOf(breaks, count)
        space = false
    }

    override fun toString() = text.toString().trimEnd()
}

internal const val COMMENT_START = "<!--"
internal const val COMMENT_END = "-->"

/** Elements whose content a browser never shows as text. */
internal val HIDDEN = setOf("script", "style", "template", "title")

/** Blocks set apart by a blank line, as their margins are in a browser. */
private val PARAGRAPHS = setOf("blockquote", "h1", "h2", "h3", "h4", "h5", "h6", "hr", "ol", "p", "pre", "table", "ul")

/** Blocks that start on a new line and end one. */
private val LINES =
    setOf(
        "address",
        "article",
        "aside",
        "center",
        "dd",
        "div",
        "dl",
        "dt",
        "footer",
        "form",
        "header",
        "li",
        "section",
        "tr",
    )

/** Elements that never have content, so hiding one hides nothing after it. */
internal val VOID = setOf("area", "br", "col", "embed", "hr", "img", "input", "link", "meta", "source", "track", "wbr")

/** Table cells, kept apart by a space. */
private val CELLS = setOf("td", "th")
