package com.otusfoss.mail.feature.read.domain

import com.otusfoss.mail.core.messages.domain.quotes.ownText
import com.otusfoss.mail.core.text.textLinks

/** A missing middle part has this marker even when the final part arrived in full. */
internal const val GAP_NOTE = "[Part of the message is missing here.]"

/** Mail's plain-text chunks omit exactly one newline between adjacent items. */
internal fun List<String>.highlightBody(): HighlightBody? {
    val text = joinToString("\n")
    if (text.isBlank() || text.length > HIGHLIGHT_TEXT_LIMIT || GAP_NOTE in text) return null
    val excluded = text.highlightExclusions()
    val blocked = excluded.firstOrNull() == HighlightRange(0, text.length)
    // A quote still mixed with replies has no reliable mapping. Never use the shortened text.

    val links = textLinks(text).map { HighlightRange(it.range.first, it.range.last + 1) }
    return HighlightBody(text, excluded = excluded, links = links).takeUnless { blocked || ownText(text).text != text }
}

/** Reject the whole answer if even one phrase would need clipping or could cover a link. */
internal fun HighlightBody.byChunk(
    chunks: List<String>,
    ranges: List<HighlightRange>,
): List<List<HighlightRange>>? {
    if (ranges.size > HIGHLIGHT_PHRASE_LIMIT || !safeRanges(ranges)) return null
    return chunks.localRanges(ranges)
}

private fun List<String>.localRanges(ranges: List<HighlightRange>): List<List<HighlightRange>>? {
    val chunks = this
    val result = List(chunks.size) { mutableListOf<HighlightRange>() }
    var chunk = 0
    var offset = 0
    for (range in ranges) {
        val (start, end) = range
        while (chunk < chunks.size && start >= offset + chunks[chunk].length) {
            offset += chunks[chunk].length + 1
            chunk++
        }
        if (chunk >= chunks.size || start < offset || end > offset + chunks[chunk].length) return null
        result[chunk].add(HighlightRange(start - offset, end - offset))
    }
    return result
}

private fun HighlightBody.safeRanges(ranges: List<HighlightRange>): Boolean =
    ranges.withIndex().all { (index, range) ->
        val (start, end) = range
        val previous = ranges.getOrNull(index - 1)?.endExclusive ?: 0
        start >= previous && start < end && end <= text.length && text.hasSafeEdges(start, end) &&
            excluded.none(range::overlaps) && links.none(range::overlaps)
    }

private fun String.hasSafeEdges(
    start: Int,
    end: Int,
): Boolean {
    val joinedLeft = start > 0 && !this[start - 1].isWhitespace()
    val joinedRight = end < length && !this[end].isWhitespace()
    if (joinedLeft || joinedRight) return false
    val first = this[start]
    val last = this[end - 1]
    return !first.isWhitespace() && !last.isWhitespace() &&
        !first.isLowSurrogate() && !last.isHighSurrogate() &&
        first.category !in DETACHED && last.category != CharCategory.FORMAT
}

private val DETACHED =
    setOf(
        CharCategory.FORMAT,
        CharCategory.NON_SPACING_MARK,
        CharCategory.COMBINING_SPACING_MARK,
        CharCategory.ENCLOSING_MARK,
    )
