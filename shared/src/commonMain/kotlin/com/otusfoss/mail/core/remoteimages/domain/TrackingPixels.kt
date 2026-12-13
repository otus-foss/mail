package com.otusfoss.mail.core.remoteimages.domain

/**
 * The addresses of [remoteImageUrls] worth fetching: those shown by at least one `<img>` that is not
 * an obvious tracking pixel. An image counts as a pixel when both its `width` and `height`
 * attributes are at most 2 and its inline style does not resize it, or when its inline style hides
 * it (`display:none`, `visibility:hidden`) or sets its width or height to 0. When a style sets a
 * property twice, the one CSS would use counts.
 *
 * This only saves bandwidth and cache space on images nobody sees. It is not a privacy measure: on
 * the relay route a fetched pixel reveals no more than any other image, and a sender can always make
 * a tracker look like a real image. It stays conservative, so a visible image is never dropped.
 */
fun visibleImageUrls(html: String): List<String> {
    val shown =
        imageTags(html)
            .filterNot(::isObviousPixel)
            .mapNotNull(::remoteImageUrl)
            .toSet()
    return remoteImageUrls(html).filter { it in shown }
}

private fun isObviousPixel(attributes: Map<String, String>): Boolean {
    val width = attributes["width"]?.let(::pixelLength)
    val height = attributes["height"]?.let(::pixelLength)
    val style = attributes["style"]?.let(::styleProperties).orEmpty()
    val tiny = width != null && height != null && width <= MAX_PIXEL_SIDE && height <= MAX_PIXEL_SIDE
    val resized = "width" in style || "height" in style
    return (tiny && !resized) || HIDING.any { (property, value) -> style[property]?.let(value::matches) == true }
}

/** The pixels a `width` or `height` attribute such as `1` or `1px` gives; null for anything else, such as `100%`. */
private fun pixelLength(value: String): Double? =
    PIXEL_LENGTH
        .matchEntire(value.trim().lowercase())
        ?.groupValues
        ?.get(1)
        ?.toDoubleOrNull()

/**
 * A `style` attribute's properties by lowercase name, resolved as CSS does: a property set again
 * replaces the earlier value, unless only the earlier one is `!important`.
 */
private fun styleProperties(style: String): Map<String, String> {
    val resolved = mutableMapOf<String, Pair<String, Boolean>>()
    style
        .lowercase()
        .split(';')
        .filter { ':' in it }
        .forEach { declaration ->
            val value = declaration.substringAfter(':')
            val important = IMPORTANT in value
            val property = declaration.substringBefore(':').trim()
            if (resolved[property]?.second != true ||
                important
            ) {
                resolved[property] = value.replace(IMPORTANT, "").trim() to important
            }
        }
    return resolved.mapValues { (_, value) -> value.first }
}

private const val IMPORTANT = "!important"

private const val MAX_PIXEL_SIDE = 2.0

private val PIXEL_LENGTH = Regex("""(\d+(?:\.\d+)?)(?:px)?""")
private val ZERO_LENGTH = Regex("""0+(?:\.0+)?(?:px|em|rem|%|pt)?""")
private val HIDING =
    mapOf(
        "display" to Regex("none"),
        "visibility" to Regex("hidden"),
        "width" to ZERO_LENGTH,
        "height" to ZERO_LENGTH,
    )
