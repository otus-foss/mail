package com.otusfoss.mail.feature.read.domain

/**
 * An `http` or `https` address as a browser reads it: its [text], the [host] it really opens, and
 * where that host is [written] in the text. [hasMore] says whether a port, path, or anything else
 * follows the host, and [hasUser] whether a user part, which can pose as the host, comes before it.
 */
internal class WebAddress(
    val text: String,
    val host: String,
    val written: IntRange,
    val hasMore: Boolean,
    val hasUser: Boolean,
)

/**
 * [text] read by the WHATWG URL rules, which browsers follow and which differ from RFC 3986: spaces
 * at the ends and any tab or line break go, a backslash counts as a slash, any number of slashes
 * may follow the scheme, and the host starts after the last `@`. Null when it is no web address.
 */
internal fun webAddress(text: String): WebAddress? {
    val address = text.trim { it <= ' ' }.filterNot { it in "\t\n\r" }
    return SCHEME.find(address)?.let { addressFrom(address, start = it.range.last + 1) }
}

/** The parts of [address], whose user part or host begins at [start]. */
private fun addressFrom(
    address: String,
    start: Int,
): WebAddress? {
    val end = address.indexOfAny(charArrayOf('/', '\\', '?', '#'), start).orEnd(address)
    val hostStart = maxOf(address.lastIndexOf('@', end - 1) + 1, start)
    // The colons inside an IPv6 address's brackets do not start a port.
    val bracket = address.indexOf(']', hostStart).takeIf { it in hostStart..<end } ?: hostStart
    val hostEnd = address.indexOf(':', bracket).takeIf { it in bracket..<end } ?: end
    val validPort = address.substring(hostEnd, end).drop(1).all { it in '0'..'9' }
    val host = browserHost(address.substring(hostStart, hostEnd))?.takeIf { validPort } ?: return null
    val hasMore = hostEnd < address.length
    return WebAddress(address, host, hostStart..<hostEnd, hasMore, hasUser = hostStart > start)
}

private fun Int.orEnd(text: String): Int = if (this < 0) text.length else this

private val SCHEME = Regex("""^https?:[/\\]*""", RegexOption.IGNORE_CASE)
