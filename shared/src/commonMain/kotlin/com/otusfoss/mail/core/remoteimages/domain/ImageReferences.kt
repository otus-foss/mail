package com.otusfoss.mail.core.remoteimages.domain

/**
 * The remote image addresses a message's [html] shows, each once, in document order: every `<img>`
 * `src`, or the first `srcset` candidate of an `<img>` without one. Only `https:` addresses count;
 * `http:` images keep their placeholder on the relay route. Character references in the attribute
 * are decoded as a browser does: `&amp;`, `&quot;`, and the numeric ones, such as `&#x3D;` for "=".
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
    REFERENCE.replace(value) { match ->
        val (name, decimal, hex) = match.destructured
        val code = decimal.toIntOrNull() ?: hex.toIntOrNull(HEX)
        when {
            name == "quot" -> "\""
            name.isNotEmpty() -> "&"
            code != null && code <= Char.MAX_VALUE.code -> code.toChar().toString()
            else -> match.value
        }
    }

private val REFERENCE = Regex("""&(?:(amp|AMP|quot);|#(\d+);?|#[xX]([0-9a-fA-F]+);?)""")
private const val HEX = 16
