package com.otusfoss.mail.core.messages.data

import com.otusfoss.core.text.findAllWithOneMatcher
import com.otusfoss.mail.core.text.COMMENT_START
import com.otusfoss.mail.core.text.HIDDEN
import com.otusfoss.mail.core.text.commentEnd
import com.otusfoss.mail.core.text.htmlAttributes
import com.otusfoss.mail.core.text.opensTag
import com.otusfoss.mail.core.text.tagEnd

/**
 * Whether a tag's [attributes] hide its element: a `hidden` attribute, or a `style` that sets
 * `display: none`, `visibility: hidden`, or `max-height: 0`. Mail hides preview lines and tracking
 * text that way, which a reader of the text should not see either. Other attributes and properties
 * that merely contain those words, such as `overflow: hidden` or `class="hidden"`, hide nothing, and
 * `mso-hide: all` hides an element in Outlook alone.
 */
internal fun hidesElement(attributes: String): Boolean =
    htmlAttributes(attributes).any { (name, value) ->
        name == "hidden" || (name == "style" && declarations(value).any(::hides))
    }

/**
 * Whether a tag's [attributes] set a font size of zero. That hides its text only when nothing inside
 * sizes it again, as the columns of a newsletter do.
 */
internal fun zeroesText(attributes: String): Boolean =
    htmlAttributes(attributes).any { (name, value) ->
        name == "style" && declarations(value).any { (property, size) -> property == "font-size" && ZERO.matches(size) }
    }

/** Each property of a `style` attribute's [style] with its value, both in lowercase. */
private fun declarations(style: String): Sequence<Pair<String, String>> =
    style
        .splitToSequence(';')
        .map { declaration -> declaration.split(':', limit = 2).map { it.trim().lowercase() } }
        .filter { it.size == 2 }
        .map { (property, value) -> property to value }

private fun hides(declaration: Pair<String, String>): Boolean {
    val (property, value) = declaration
    return when (property) {
        "display" -> value.startsWith("none")
        "visibility" -> value.startsWith("hidden")
        "max-height" -> ZERO.matches(value)
        else -> false
    }
}

/**
 * Where the elements of [html] that an end tag closes end. The whole markup is matched once, at the
 * first question, so a body full of hidden elements left open is not searched again from each one.
 */
internal class ElementEnds(
    private val html: String,
) {
    private var ends: Map<Int, Int>? = null
    private val sizes by lazy { SIZED.findAllWithOneMatcher(html).map { it.range.first }.toList() }

    /**
     * The index after the end tag that closes the element whose content starts at [contentStart], or
     * null when none does, as when markup leaves it open. Questions come in the order of the markup.
     */
    fun after(contentStart: Int): Int? {
        val known = ends ?: html.elementEnds()
        ends = known
        return known[contentStart]
    }

    /** Whether the markup from [start] until [end] declares a font size other than zero. */
    fun sizesTextBetween(
        start: Int,
        end: Int,
    ): Boolean {
        val next = sizes.binarySearch(start).let { if (it < 0) -it - 1 else it }
        return next < sizes.size && sizes[next] < end
    }
}

/**
 * For each element that an end tag closes, where its content starts and where it ends. An end tag
 * closes the last element of its name still open. Comments and the content of elements that hold no
 * markup are skipped.
 */
private fun String.elementEnds(): Map<Int, Int> {
    val ends = mutableMapOf<Int, Int>()
    val open = mutableMapOf<String, MutableList<Int>>()
    var start = indexOf('<')
    while (start >= 0) {
        val next =
            when {
                startsWith(COMMENT_START, start) -> commentEnd(start)
                opensTag(start + 1) -> matchTag(start, open, ends)
                else -> start + 1
            }
        start = indexOf('<', next)
    }
    return ends
}

/** Opens or closes the element of the tag at [start], and returns where the markup goes on. */
private fun String.matchTag(
    start: Int,
    open: MutableMap<String, MutableList<Int>>,
    ends: MutableMap<Int, Int>,
): Int {
    val closing = getOrNull(start + 1) == '/'
    val nameStart = start + if (closing) 2 else 1
    val nameEnd = (nameStart until length).firstOrNull { !this[it].isLetterOrDigit() } ?: length
    val name = substring(nameStart, nameEnd).lowercase()
    val end = tagEnd(nameEnd)
    val selfClosing = substring(nameEnd, end).trimEnd('>', ' ').endsWith('/')
    when {
        closing -> open[name]?.removeLastOrNull()?.let { ends[it] = end }
        !selfClosing -> open.getOrPut(name) { mutableListOf() }.add(end)
    }
    return if (!closing && name in HIDDEN) hiddenContentEnd(end, name) else end
}

private const val NOTHING = """0(?:\.0*)?(?:px|pt|em|rem|%)?"""
private val ZERO = Regex("""$NOTHING(?: ?!important)?""")

/** A `font-size` or `font` declaration that is not zero. */
private val SIZED =
    Regex("""font(?:-size)?\s*:(?!\s*$NOTHING\s*(?:[;!"'}]|$))""", RegexOption.IGNORE_CASE)
