package com.otusfoss.mail.core.remoteimages.domain

/**
 * The attributes of each `<img>` tag in [html], by lowercase name. A repeated attribute keeps its
 * first value, as browsers do, so the address read here is the one the page shows. One pass reads
 * the whole text: a `>` inside a quoted value does not end a tag, a tag longer than [MAX_TAG_CHARS]
 * is skipped with everything inside it, and a tag the text cuts off, as in a truncated body, is
 * left out while the tags before it count.
 */
internal fun imageTags(html: String): Sequence<Map<String, String>> =
    generateSequence(nextTag(html, 0)) { tag -> nextTag(html, tag.next) }.mapNotNull { it.attributes }

/** One `<img` found: its [attributes], or null for one skipped, and where the search goes on. */
private class FoundTag(
    val attributes: Map<String, String>?,
    val next: Int,
)

/** The next `<img` at or after [from]; null when there is none. */
private fun nextTag(
    html: String,
    from: Int,
): FoundTag? {
    val start = html.indexOf(IMG, from, ignoreCase = true)
    val name = start + IMG.length
    val otherTag = start >= 0 && html.getOrNull(name)?.isNameChar() == true
    val end = if (start < 0 || otherTag) -1 else tagEnd(html, name)
    return when {
        start < 0 -> null
        otherTag -> FoundTag(null, name)
        end < 0 -> FoundTag(null, minOf(html.length, start + MAX_TAG_CHARS))
        else -> FoundTag(attributes(html, name, end), end + 1)
    }
}

/**
 * Where the tag whose attributes start at [from] ends: its `>` outside a quoted value, or -1 when
 * none comes within [MAX_TAG_CHARS]. A quote opens a value only right after an `=`.
 */
private fun tagEnd(
    html: String,
    from: Int,
): Int {
    val limit = minOf(html.length, from + MAX_TAG_CHARS)
    var quote: Char? = null
    var afterEquals = false
    for (index in from until limit) {
        val char = html[index]
        when {
            quote != null -> if (char == quote) quote = null
            char == '>' -> return index
            afterEquals && (char == '"' || char == '\'') -> quote = char
        }
        if (quote == null && !char.isWhitespace()) afterEquals = char == '='
    }
    return -1
}

/** The attributes with a value between [from] and [end], the first of each name kept. */
private fun attributes(
    html: String,
    from: Int,
    end: Int,
): Map<String, String> {
    val found = mutableMapOf<String, String>()
    var index = from
    while (index < end) {
        val (attribute, next) = attributeAt(html, index, end)
        if (attribute != null && attribute.first !in found) found += attribute
        index = next
    }
    return found
}

/**
 * The attribute at or after [index] as its lowercase name and value, or null for one without a
 * value, and the index after it.
 */
private fun attributeAt(
    html: String,
    index: Int,
    end: Int,
): Pair<Pair<String, String>?, Int> {
    val nameStart = skip(html, index, end) { it.isWhitespace() || it == '/' }
    val nameEnd = skip(html, nameStart, end) { it.isNameChar() }
    val equals = skip(html, nameEnd, end) { it.isWhitespace() }
    return when {
        nameEnd == nameStart -> {
            null to nameStart + 1
        }

        equals >= end || html[equals] != '=' -> {
            null to equals
        }

        else -> {
            valued(
                html.substring(nameStart, nameEnd).lowercase(),
                html,
                skip(html, equals + 1, end) {
                    it.isWhitespace()
                },
                end,
            )
        }
    }
}

/** [name] with the value at [index], and the index after it. */
private fun valued(
    name: String,
    html: String,
    index: Int,
    end: Int,
): Pair<Pair<String, String>?, Int> {
    val (value, next) = valueAt(html, index, end)
    return (name to value) to next
}

/** The first index from [from] up to [end] whose character does not [match]. */
private inline fun skip(
    html: String,
    from: Int,
    end: Int,
    match: (Char) -> Boolean,
): Int {
    var index = from
    while (index < end && match(html[index])) index++
    return index
}

/** The value starting at [index], quoted or bare, and the index after it. */
private fun valueAt(
    html: String,
    index: Int,
    end: Int,
): Pair<String, Int> {
    val quote = html.getOrNull(index)?.takeIf { (it == '"' || it == '\'') && index < end }
    if (quote != null) {
        val close = skip(html, index + 1, end) { it != quote }
        return html.substring(index + 1, close) to close + 1
    }
    val stop = skip(html, index, end) { !it.isWhitespace() }
    return html.substring(index, stop) to stop
}

/** A character of an attribute name, or one that continues a tag name such as `<image`. */
private fun Char.isNameChar(): Boolean = isLetterOrDigit() || this == '-' || this == '_' || this == ':'

private const val IMG = "<img"

/** The longest `<img>` tag read; a sender cannot make the scan read further for one tag. */
internal const val MAX_TAG_CHARS: Int = 8 * 1024
