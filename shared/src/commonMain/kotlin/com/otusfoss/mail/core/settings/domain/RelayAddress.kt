package com.otusfoss.mail.core.settings.domain

/**
 * Where a relay listens: TLS to [host] on [port]. The host is lowercase ASCII; a name in another
 * script is kept in its `xn--` form, the one certificates and DNS use.
 */
data class RelayAddress(
    val host: String,
    val port: Int = HTTPS_PORT,
) {
    /** The relay's origin, `https://host` or `https://host:port`, as [ImageRoute.OwnRelay] keeps it. */
    val url: String get() = if (port == HTTPS_PORT) "https://$host" else "https://$host:$port"
}

/**
 * The relay [text] names, or null when it names none. A bare host means `https://`; `http://` and
 * every other scheme are refused, since tunnels and the token only travel over TLS. An address is
 * an origin: a user name, path, query, or fragment is refused rather than dropped, so nobody
 * believes a part of what they typed is used when it is not. One trailing slash is fine.
 */
fun parseRelayUrl(text: String): RelayAddress? {
    val authority = httpsAuthority(text.trim()) ?: return null
    val port = if (':' in authority) authority.substringAfterLast(':').toPort() else HTTPS_PORT
    val host = asciiHost(authority.substringBeforeLast(':'))
    return if (host == null || port == null) null else RelayAddress(host, port)
}

/** The host and port part of [address], or null when it names another scheme or more than an origin. */
private fun httpsAuthority(address: String): String? {
    val schemed = SCHEME_END in address
    val https = !schemed || address.substringBefore(SCHEME_END).equals("https", ignoreCase = true)
    val authority = (if (schemed) address.substringAfter(SCHEME_END) else address).removeSuffix("/")
    return authority.takeIf { https && it.none { char -> char in NOT_IN_AN_ORIGIN || char.isWhitespace() } }
}

private fun String.toPort(): Int? =
    takeIf { length in 1..PORT_DIGITS && all { it in '0'..'9' } }?.toInt()?.takeIf {
        it in
            1..MAX_PORT
    }

/** [host] in lowercase ASCII, with each label in another script as its `xn--` form; null when it is no host name. */
private fun asciiHost(host: String): String? {
    val labels = host.lowercase().split('.').map { asciiLabel(it) ?: return null }
    return labels.joinToString(".").takeIf { it.length <= MAX_HOST_LENGTH }
}

private fun asciiLabel(label: String): String? {
    val wellFormed = label.isNotEmpty() && !label.startsWith('-') && !label.endsWith('-')
    val ascii =
        when {
            !wellFormed || !label.all { it == '-' || it.isLetterOrDigit() || it.isSurrogate() } -> null
            label.all { it.code < FIRST_NON_ASCII } -> label
            else -> ACE_PREFIX + punycode(label.unicodePoints())
        }
    return ascii?.takeIf { it.length <= MAX_LABEL_LENGTH }
}

/** The Unicode code points of this text, joining each surrogate pair. */
private fun String.unicodePoints(): List<Int> =
    buildList {
        var index = 0
        while (index < length) {
            val high = this@unicodePoints[index]
            val low = this@unicodePoints.getOrNull(index + 1)
            if (high.isHighSurrogate() && low?.isLowSurrogate() == true) {
                add(
                    SUPPLEMENTARY_START + ((high - Char.MIN_HIGH_SURROGATE) shl SURROGATE_BITS) +
                        (low - Char.MIN_LOW_SURROGATE),
                )
                index += 2
            } else {
                add(high.code)
                index++
            }
        }
    }

/** [label] as Punycode (RFC 3492, section 6.3), without the `xn--` prefix. */
private fun punycode(label: List<Int>): String {
    val basic = label.filter { it < FIRST_NON_ASCII }
    val text = StringBuilder(basic.map(Int::toChar).joinToString(""))
    if (basic.isNotEmpty()) text.append('-')
    var current = FIRST_NON_ASCII
    var delta = 0
    var bias = INITIAL_BIAS
    var handled = basic.size
    while (handled < label.size) {
        val next = label.filter { it >= current }.min()
        delta += (next - current) * (handled + 1)
        current = next
        label.forEach { point ->
            if (point < current) delta++
            if (point == current) {
                text.appendDelta(delta, bias)
                bias = adaptedBias(delta, handled + 1, first = handled == basic.size)
                delta = 0
                handled++
            }
        }
        delta++
        current++
    }
    return text.toString()
}

/** Appends [delta] as a variable-length integer under [bias] (RFC 3492, section 3.3). */
private fun StringBuilder.appendDelta(
    delta: Int,
    bias: Int,
) {
    var rest = delta
    var position = BASE
    while (true) {
        val threshold = (position - bias).coerceIn(T_MIN, T_MAX)
        if (rest < threshold) break
        append(digit(threshold + (rest - threshold) % (BASE - threshold)))
        rest = (rest - threshold) / (BASE - threshold)
        position += BASE
    }
    append(digit(rest))
}

/** The bias after a delta (RFC 3492, section 6.1). */
private fun adaptedBias(
    delta: Int,
    points: Int,
    first: Boolean,
): Int {
    var scaled = if (first) delta / DAMP else delta / 2
    scaled += scaled / points
    var steps = 0
    while (scaled > (BASE - T_MIN) * T_MAX / 2) {
        scaled /= BASE - T_MIN
        steps += BASE
    }
    return steps + BASE * scaled / (scaled + SKEW)
}

private fun digit(value: Int): Char = if (value < LETTERS) 'a' + value else '0' + (value - LETTERS)

private const val HTTPS_PORT = 443
private const val MAX_PORT = 65_535
private const val PORT_DIGITS = 5
private const val MAX_HOST_LENGTH = 253
private const val MAX_LABEL_LENGTH = 63
private const val SCHEME_END = "://"

// A user name, path, query, fragment, IPv6 literal, or escape: none belongs in a relay's origin.
private const val NOT_IN_AN_ORIGIN = "/\\?#@[]%"
private const val ACE_PREFIX = "xn--"
private const val FIRST_NON_ASCII = 0x80
private const val SUPPLEMENTARY_START = 0x10000
private const val SURROGATE_BITS = 10

// Punycode's parameters (RFC 3492, section 5).
private const val BASE = 36
private const val T_MIN = 1
private const val T_MAX = 26
private const val SKEW = 38
private const val DAMP = 700
private const val INITIAL_BIAS = 72
private const val LETTERS = 26
