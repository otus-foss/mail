package com.otusfoss.mail.core.remoteimages.domain

/**
 * The addresses of [remoteImageUrls] worth fetching: those shown by at least one `<img>` that is not
 * an obvious tracking pixel. An image counts as a pixel when both its `width` and `height`
 * attributes are at most 2 and its inline style does not resize it, or when its inline style hides
 * it (`display:none`, `visibility:hidden`) or sets its width or height to 0.
 *
 * This only saves bandwidth and cache space on images nobody sees. It is not a privacy measure: on
 * the relay route a fetched pixel reveals no more than any other image, and a sender can always make
 * a tracker look like a real image. It stays conservative, so a visible image is never dropped.
 */
fun visibleImageUrls(html: String): List<String> {
    val shown =
        IMG_TAG
            .findAll(html)
            .filterNot { isObviousPixel(it.value) }
            .flatMap { remoteImageUrls(it.value) }
            .toSet()
    return remoteImageUrls(html).filter { it in shown }
}

private fun isObviousPixel(tag: String): Boolean {
    val attributes = ATTRIBUTE.findAll(tag).associate { it.groupValues[1].lowercase() to attributeValue(it) }
    val width = attributes["width"]?.let(::pixelLength)
    val height = attributes["height"]?.let(::pixelLength)
    val declarations = attributes["style"]?.let(::styleDeclarations).orEmpty()
    val resized = declarations.any { (property, _) -> property == "width" || property == "height" }
    val tiny = width != null && height != null && width <= MAX_PIXEL_SIDE && height <= MAX_PIXEL_SIDE
    return (tiny && !resized) || declarations.any { (property, value) -> HIDING[property]?.matches(value) == true }
}

/** The pixels a `width` or `height` attribute such as `1` or `1px` gives; null for anything else, such as `100%`. */
private fun pixelLength(value: String): Double? =
    PIXEL_LENGTH
        .matchEntire(value.trim().lowercase())
        ?.groupValues
        ?.get(1)
        ?.toDoubleOrNull()

/** A `style` attribute's declarations as lowercase property and value pairs. */
private fun styleDeclarations(style: String): List<Pair<String, String>> =
    style
        .lowercase()
        .split(';')
        .filter { ':' in it }
        .map { declaration -> declaration.substringBefore(':').trim() to declaration.substringAfter(':').cleanValue() }

private fun String.cleanValue(): String = replace("!important", "").trim()

/** The first non-empty of the double-quoted, single-quoted, and bare value groups. */
private fun attributeValue(match: MatchResult): String =
    match.groupValues
        .drop(2)
        .firstOrNull { it.isNotEmpty() }
        .orEmpty()

private const val MAX_PIXEL_SIDE = 2.0

private val IMG_TAG = Regex("""<img\b[^>]*>""", RegexOption.IGNORE_CASE)
private val ATTRIBUTE = Regex("""\s([a-zA-Z-]+)\s*=\s*(?:"([^"]*)"|'([^']*)'|([^\s"'>]+))""")
private val PIXEL_LENGTH = Regex("""(\d+(?:\.\d+)?)(?:px)?""")
private val ZERO_LENGTH = Regex("""0+(?:\.0+)?(?:px|em|rem|%|pt)?""")
private val HIDING =
    mapOf(
        "display" to Regex("none"),
        "visibility" to Regex("hidden"),
        "width" to ZERO_LENGTH,
        "height" to ZERO_LENGTH,
    )
