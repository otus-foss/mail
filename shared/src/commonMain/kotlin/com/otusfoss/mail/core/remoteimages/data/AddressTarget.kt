package com.otusfoss.mail.core.remoteimages.data

/**
 * [rest], what follows an address's host, as the path and query a request sends: starting with
 * `/`, its path without `.` and `..` segments (RFC 3986, 5.2.4), and percent-encoded by UTF-8 bytes
 * wherever a character may not stand in a path or query (section 3.3, 3.4), such as a quote, a
 * brace, a lone `%`, or anything outside ASCII. Null when it holds a backslash, which browsers read as
 * a slash and other parsers do not.
 */
internal fun targetOf(rest: String): String? {
    if ('\\' in rest) return null
    val target = if (rest.startsWith('/')) rest else "/$rest"
    val path = target.substringBefore('?')
    val query = target.substring(path.length)
    return encoded(withoutDotSegments(path)) + encoded(query)
}

/** [path] with its dot segments removed, `%2e` counting as a dot like in browsers. */
private fun withoutDotSegments(path: String): String {
    val segments = path.split('/').drop(1)
    val kept =
        segments.fold(listOf<String>()) { kept, segment ->
            when (dotSegment(segment)) {
                "." -> kept
                ".." -> kept.dropLast(1)
                else -> kept + segment
            }
        }
    val endsInFolder = dotSegment(segments.lastOrNull().orEmpty()) != null && kept.isNotEmpty()
    return "/" + kept.joinToString("/") + if (endsInFolder) "/" else ""
}

/** `.` or `..` when [segment] is one, written plainly or encoded; null for any other segment. */
private fun dotSegment(segment: String): String? =
    segment.lowercase().replace("%2e", ".").takeIf {
        it == "." ||
            it == ".."
    }

private fun encoded(text: String): String {
    val bytes = text.encodeToByteArray()
    return buildString {
        bytes.forEachIndexed { index, byte ->
            val value = byte.toInt() and BYTE_MASK
            val char = value.toChar()
            val kept = value < ASCII_LIMIT && (char in ALLOWED || (char == '%' && isEscapeAt(bytes, index)))
            if (kept) append(char) else appendEscaped(value)
        }
    }
}

private fun StringBuilder.appendEscaped(value: Int) {
    append('%').append(HEX[value shr NIBBLE_BITS]).append(HEX[value and NIBBLE_MASK])
}

/** Whether a `%` at [index] starts an escape, two hex digits, which stays as it is. */
private fun isEscapeAt(
    bytes: ByteArray,
    index: Int,
): Boolean =
    (1..2).all {
        bytes
            .getOrNull(index + it)
            ?.toInt()
            ?.toChar()
            ?.let(HEX_DIGITS::contains) == true
    }

/** Unreserved and sub-delimiter characters, and `:`, `@`, `/`, and `?`, which may stand in a path or query. */
private val ALLOWED = ('a'..'z').toSet() + ('A'..'Z') + ('0'..'9') + "-._~!$&'()*+,;=:@/?".toSet()
private val HEX_DIGITS = ('0'..'9').toSet() + ('a'..'f') + ('A'..'F')
private const val BYTE_MASK = 0xFF
private const val NIBBLE_BITS = 4
private const val NIBBLE_MASK = 0xF
private const val HEX = "0123456789ABCDEF"
