package com.otusfoss.mail.core.settings.domain

import com.otusfoss.mail.core.text.punycodeLabel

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
 * believes a part of what they typed is used when it is not. One trailing slash is fine. The host
 * is a DNS name or a dotted IPv4 address; a name that ends in a number is nothing else.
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
    val origin = address.length <= MAX_ADDRESS_LENGTH && authority.none { it in NOT_IN_AN_ORIGIN || it.isWhitespace() }
    return authority.takeIf { https && origin }
}

private fun String.toPort(): Int? =
    takeIf { length in 1..PORT_DIGITS && all { it in '0'..'9' } }
        ?.toInt()
        ?.takeIf { it in 1..MAX_PORT }

/** [host] in lowercase ASCII, with each label in another script as its `xn--` form; null when it is no host. */
private fun asciiHost(host: String): String? {
    val labels = host.lowercase().split('.').map { asciiLabel(it) ?: return null }
    val numeric = labels.last().all { it in '0'..'9' }
    return labels.joinToString(".").takeIf { it.length <= MAX_HOST_LENGTH && (!numeric || labels.isIpv4()) }
}

/** Whether these labels are the four decimal parts of an IPv4 address, written without leading zeros. */
private fun List<String>.isIpv4(): Boolean =
    size == IPV4_PARTS &&
        all { part -> part.length <= IPV4_DIGITS && part.all { it in '0'..'9' } && part.toInt() <= MAX_IPV4_PART } &&
        none { it.length > 1 && it.startsWith('0') }

private fun asciiLabel(label: String): String? {
    val shaped =
        label.isNotEmpty() && label.length <= MAX_LABEL_LENGTH && !label.startsWith('-') && !label.endsWith('-')
    val ascii =
        when {
            !shaped -> null
            label.all { it.code < FIRST_NON_ASCII } -> label.takeIf { it.all(::isAsciiHostChar) }
            else -> punycodeLabel(label, ::isLabelPoint)
        }
    return ascii?.takeIf { it.length <= MAX_LABEL_LENGTH }
}

/**
 * Whether [point] is a letter, a digit, or a hyphen. Beyond the basic plane, where Kotlin knows no
 * character classes, only the planes that hold scripts are accepted: not the unassigned planes,
 * tags and variation selectors, private use, or noncharacters.
 */
private fun isLabelPoint(point: Int): Boolean =
    when {
        point < SUPPLEMENTARY_START -> point.toChar().let { it == '-' || it.isLetterOrDigit() }
        else -> point < FIRST_UNASSIGNED_PLANE && point and PLANE_MASK < FIRST_NONCHARACTER
    }

private fun isAsciiHostChar(char: Char): Boolean = char == '-' || char in 'a'..'z' || char in '0'..'9'

private const val HTTPS_PORT = 443
private const val MAX_PORT = 65_535
private const val PORT_DIGITS = 5

// Longer than any origin: a 253-character host with a scheme, a port, and a slash.
private const val MAX_ADDRESS_LENGTH = 300
private const val MAX_HOST_LENGTH = 253
private const val MAX_LABEL_LENGTH = 63
private const val SCHEME_END = "://"
private const val IPV4_PARTS = 4
private const val IPV4_DIGITS = 3
private const val MAX_IPV4_PART = 255

// A user name, path, query, fragment, IPv6 literal, or escape: none belongs in a relay's origin.
private const val NOT_IN_AN_ORIGIN = "/\\?#@[]%"
private const val FIRST_NON_ASCII = 0x80

// Planes 1 to 3 hold scripts and ideographs; 4 to 13 are unassigned, 14 holds tags, 15 and 16 are private.
private const val SUPPLEMENTARY_START = 0x10000
private const val FIRST_UNASSIGNED_PLANE = 0x40000
private const val PLANE_MASK = 0xFFFF
private const val FIRST_NONCHARACTER = 0xFFFE
