package com.otusfoss.mail.core.remoteimages.domain

/**
 * The remote image addresses a message's [html] shows, each once, in document order: every `<img>`
 * `src`, or the first `srcset` candidate of an `<img>` without one. Only `https:` addresses count;
 * `http:` images keep their placeholder on the relay route. Character references in the attribute
 * are decoded the way a browser would for the common cases (`&amp;`, `&quot;`, `&#39;`).
 */
fun remoteImageUrls(html: String): List<String> =
    imageTags(html)
        .mapNotNull(::remoteImageUrl)
        .distinct()
        .toList()

/** The `https:` address an `<img>` with [attributes] shows, decoded and trimmed, or null. */
internal fun remoteImageUrl(attributes: Map<String, String>): String? =
    shownAddress(attributes)
        ?.let(::decodeEntities)
        ?.trim()
        ?.takeIf { it.startsWith("https://", ignoreCase = true) }

/** The `src`, or the first `srcset` candidate of an image without one. */
private fun shownAddress(attributes: Map<String, String>): String? =
    attributes["src"]?.takeIf { it.isNotBlank() }
        ?: attributes["srcset"]
            ?.substringBefore(',')
            ?.trim()
            ?.takeWhile { !it.isWhitespace() }

private fun decodeEntities(value: String): String =
    value
        .replace("&quot;", "\"")
        .replace("&#39;", "'")
        .replace("&#x27;", "'")
        .replace("&amp;", "&")
