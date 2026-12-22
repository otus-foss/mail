package com.otusfoss.mail.core.messages.data

/**
 * Whether a tag's [attributes] hide its element: a `hidden` attribute, or a `style` that sets
 * `display: none` or `visibility: hidden`. Mail hides preview lines and tracking text that way,
 * which a reader of the text should not see either. Other attributes and properties that merely
 * contain those words, such as `overflow: hidden` or `class="hidden"`, hide nothing.
 */
internal fun hidesElement(attributes: String): Boolean =
    htmlAttributes(attributes).any { (name, value) ->
        name == "hidden" || (name == "style" && hidingStyle(value))
    }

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

/** Whether a `style` attribute's [style] declares `display: none` or `visibility: hidden`. */
private fun hidingStyle(style: String): Boolean =
    style
        .split(';')
        .map { declaration -> declaration.split(':', limit = 2).map { it.trim().lowercase() } }
        .filter { it.size == 2 }
        .any { (property, value) -> HIDING.any { (hiding, start) -> property == hiding && value.startsWith(start) } }

/**
 * Where the elements of [html] that an end tag closes end. The whole markup is matched once, at the
 * first question, so a body full of hidden elements left open is not searched again from each one.
 */
internal class ElementEnds(
    private val html: String,
) {
    private var ends: Map<Int, Int>? = null

    /**
     * The index after the end tag that closes the element whose content starts at [contentStart], or
     * null when none does, as when markup leaves it open. Questions come in the order of the markup.
     */
    fun after(contentStart: Int): Int? {
        val known = ends ?: html.elementEnds()
        ends = known
        return known[contentStart]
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

/** An attribute: its name, then its value in double quotes, single quotes, or none. */
private val ATTRIBUTE = Regex("""([^\s"'=/>]+)(?:\s*=\s*(?:"([^"]*)"|'([^']*)'|([^\s"'>]+)))?""")

/** The style declarations that hide an element, by property and the start of its value. */
private val HIDING = listOf("display" to "none", "visibility" to "hidden")
