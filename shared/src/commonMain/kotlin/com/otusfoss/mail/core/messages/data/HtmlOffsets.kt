package com.otusfoss.mail.core.messages.data

import com.otusfoss.mail.core.messages.domain.HtmlReading
import com.otusfoss.mail.core.messages.domain.HtmlTextReader

internal object MessageTextReader : HtmlTextReader {
    override fun read(html: String): HtmlReading = HtmlOffsets(html)
}

/** Only non-space characters need offsets. A reference may occupy several source characters. */
internal class HtmlOffsets(
    private val html: String,
) : HtmlReading {
    private val starts = IntArray(html.length)
    private val ends = IntArray(html.length)
    private var insideProtected = false
    private val depths = mutableMapOf<String, Int>()
    override val protectedRanges = mutableListOf<IntRange>()
    override val text = html.htmlToText(offsets = this)

    fun tag(
        name: String,
        closing: Boolean,
        attributes: String,
    ) {
        if (name !in PROTECTED) return
        val depth = depths[name] ?: 0
        if (closing) {
            if (depth <= 1) depths.remove(name) else depths[name] = depth - 1
        } else if (!attributes.endsWith('/')) {
            depths[name] = depth + 1
        }
    }

    fun record(
        index: Int,
        start: Int,
        end: Int,
    ) {
        starts[index] = start
        ends[index] = end
        if (depths.isEmpty()) {
            insideProtected = false
            return
        }
        val previous = protectedRanges.lastOrNull()
        if (insideProtected && previous != null) {
            protectedRanges[protectedRanges.lastIndex] = previous.first..index
        } else {
            protectedRanges.add(index..index)
            insideProtected = true
        }
    }

    override fun sourceRanges(phrase: IntRange): List<IntRange> {
        val outside = phrase.isEmpty() || phrase.first < 0 || phrase.last >= text.length
        val blocked = protectedRanges.any { it.first <= phrase.last && phrase.first <= it.last }
        val unavailable = outside || blocked
        if (unavailable || ends[phrase.first] == 0 || ends[phrase.last] == 0) return emptyList()
        val result = mutableListOf<IntRange>()
        var start = starts[phrase.first]
        var end = ends[phrase.first]
        for (index in phrase.first + 1..phrase.last) {
            if (ends[index] == 0) continue
            val next = starts[index]
            if ((end until next).any { html[it] == '<' }) {
                result.add(start until end)
                start = next
            }
            end = ends[index]
        }
        result.add(start until end)
        return result
    }
}

private val PROTECTED =
    setOf(
        "a",
        "blockquote",
        "q",
        "del",
        "s",
        "strike",
        "code",
        "pre",
        "textarea",
        "select",
        "button",
        "svg",
        "math",
        "iframe",
        "noscript",
        "object",
        "xmp",
        "footer",
    )
