package com.otusfoss.mail.core.remoteimages.domain

/**
 * The remote image addresses a message's [html] shows, each once, in document order: every `<img>`
 * `src`, or the first `srcset` candidate of an `<img>` without one. Only `https:` addresses count;
 * `http:` images keep their placeholder on the relay route. Character references in the attribute
 * are decoded the way a browser would for the common cases (`&amp;`, `&quot;`, `&#39;`).
 */
fun remoteImageUrls(html: String): List<String> =
    IMG_TAG
        .findAll(html)
        .mapNotNull { tag -> imageAddress(tag.value) }
        .map(::decodeEntities)
        .map(String::trim)
        .filter { it.startsWith("https://", ignoreCase = true) }
        .distinct()
        .toList()

private fun imageAddress(tag: String): String? {
    val attributes = ATTRIBUTE.findAll(tag).associate { it.groupValues[1].lowercase() to attributeValue(it) }
    return attributes["src"]?.takeIf { it.isNotBlank() }
        ?: attributes["srcset"]?.substringBefore(',')?.trim()?.substringBefore(' ')
}

/** The first non-empty of the double-quoted, single-quoted, and bare value groups. */
private fun attributeValue(match: MatchResult): String =
    match.groupValues
        .drop(2)
        .firstOrNull { it.isNotEmpty() }
        .orEmpty()

private fun decodeEntities(value: String): String =
    value
        .replace("&quot;", "\"")
        .replace("&#39;", "'")
        .replace("&#x27;", "'")
        .replace("&amp;", "&")

private val IMG_TAG = Regex("""<img\b[^>]*>""", RegexOption.IGNORE_CASE)
private val ATTRIBUTE = Regex("""\s([a-zA-Z-]+)\s*=\s*(?:"([^"]*)"|'([^']*)'|([^\s"'>]+))""")
