package com.otusfoss.mail.core.messages.data

import com.otusfoss.mail.core.text.COMMENT_START
import com.otusfoss.mail.core.text.HIDDEN
import com.otusfoss.mail.core.text.VOID
import com.otusfoss.mail.core.text.commentEnd
import com.otusfoss.mail.core.text.endTagStart
import com.otusfoss.mail.core.text.htmlAttributes
import com.otusfoss.mail.core.text.opensTag
import com.otusfoss.mail.core.text.tagEnd

/**
 * Readable plain text from an HTML body part, which the app shows and quotes as text and never
 * renders. Drops what a browser does not show: comments, declarations, the content of script,
 * style, template, and title elements, which leaves nothing of the head, and elements a tag hides.
 * Blocks and `<br>` break lines, other tags go, and character references are decoded. It reads the markup once, so
 * malformed or cut-off markup costs no more than its length; a tag left open at the end is dropped.
 *
 * With [markCells], which the date finder asks for and no text that is shown does, a tab stands
 * where a table's cell ends, an empty one and each column a `colspan` covers included.
 */
internal fun String.htmlToText(
    onLink: ((address: String, label: String) -> Unit)? = null,
    markCells: Boolean = false,
): String {
    val text = PlainText(onLink, if (markCells) CellMarks() else null)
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
    val hiddenEnd =
        if (closing || name in VOID || attributes.endsWith('/')) null else elements.hiddenEnd(end, attributes)
    if (hiddenEnd != null) return hiddenEnd
    text.tag(name, closing, attributes)
    return if (!closing && name in HIDDEN) hiddenContentEnd(end, name) else end
}

/**
 * Where the element whose content starts at [from] ends, when its [attributes] hide it. A hidden
 * element with no end tag to find keeps its content rather than taking the rest away.
 */
private fun ElementEnds.hiddenEnd(
    from: Int,
    attributes: String,
): Int? =
    when {
        hidesElement(attributes) -> after(from)
        zeroesText(attributes) -> after(from)?.takeUnless { sizesTextBetween(from, it) }
        else -> null
    }

/** The index after the end tag of the hidden element [name] whose content starts at [from], or the end. */
internal fun String.hiddenContentEnd(
    from: Int,
    name: String,
): Int = endTagStart(from, name).let { if (it < 0) length else tagEnd(it + "</$name".length) }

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
    private val cells: CellMarks?,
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
        if (name in ROW_EDGES) cells?.endRow(text, onItsLine = breaks == 0)
        if (name in CELLS && !closing) cells?.open(attributes)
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
            val marked = cells?.beforeText(text, onItsLine = breaks == 0) == true
            if (space && !marked) text.append(' ')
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

    override fun toString() = text.toString().trimEnd(' ', '\n')
}

/**
 * The tabs a table's row is owed. One is written only when text follows on the same line, so cells
 * that blocks set on lines of their own leave the lines as they are without marks.
 */
private class CellMarks {
    private var owed = 0
    private var span = 0
    private var written = false

    /** Whether the last cell's text runs over more lines than one. */
    private var stacked = false

    fun open(attributes: String) {
        owed = minOf(owed + span, MOST_OWED)
        span = colspan(attributes)
    }

    /** Writes what is owed before the text of a cell, and tells whether it did. */
    fun beforeText(
        text: StringBuilder,
        onItsLine: Boolean,
    ): Boolean {
        if (owed == 0 && written && !onItsLine) stacked = true
        val apart = owed > 0 && stacked && onItsLine
        if (apart) text.append('\n')
        val mark = owed > 0 && !apart && (onItsLine || !written)
        if (owed > 0) stacked = false
        if (mark) repeat(owed) { text.append('\t') }
        owed = 0
        written = span > 0
        return mark || apart
    }

    /** The cells left empty at the end of a row count too. */
    fun endRow(
        text: StringBuilder,
        onItsLine: Boolean,
    ) {
        if (written && onItsLine) repeat(owed + maxOf(span, 1) - 1) { text.append('\t') }
        owed = 0
        span = 0
        written = false
        stacked = false
    }

    private fun colspan(attributes: String): Int {
        if (!attributes.contains("colspan", ignoreCase = true)) return 1
        val value = htmlAttributes(attributes).firstOrNull { it.first == "colspan" }?.second
        return value?.toIntOrNull()?.coerceIn(1, MOST_SPANNED) ?: 1
    }
}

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

/** Table cells, kept apart by a space. */
private val CELLS = setOf("td", "th")

private val ROW_EDGES = setOf("tr", "table")

/** More columns than a table of dates has, so hostile markup adds little. */
private const val MOST_SPANNED = 20
private const val MOST_OWED = 50
