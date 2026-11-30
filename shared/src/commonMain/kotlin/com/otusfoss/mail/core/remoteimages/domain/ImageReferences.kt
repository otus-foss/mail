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

/**
 * The attributes of each `<img>` tag in [html], by lowercase name. A repeated attribute keeps its
 * first value, as browsers do, so the address read here is the one the page shows.
 */
internal fun imageTags(html: String): Sequence<Map<String, String>> =
    IMG_TAG.findAll(html).map { tag ->
        buildMap {
            ATTRIBUTE.findAll(tag.value).forEach { match ->
                getOrPut(match.groupValues[1].lowercase()) { attributeValue(match) }
            }
        }
    }

/** The `https:` address an `<img>` with [attributes] shows, decoded and trimmed, or null. */
internal fun remoteImageUrl(attributes: Map<String, String>): String? =
    shownAddress(attributes)
        ?.let(::decodeEntities)
        ?.trim()
        ?.takeIf { it.startsWith("https://", ignoreCase = true) }

/** The `src`, or the first `srcset` candidate of an image without one. */
private fun shownAddress(attributes: Map<String, String>): String? =
    attributes["src"]?.takeIf { it.isNotBlank() }
        ?: attributes["srcset"]?.substringBefore(',')?.trim()?.substringBefore(' ')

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
