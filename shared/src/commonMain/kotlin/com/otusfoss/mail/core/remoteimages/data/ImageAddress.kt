package com.otusfoss.mail.core.remoteimages.data

/**
 * A remote image address the relay route may request: `https` on port 443 to a public DNS host
 * name, in one plain form. [host] is lowercase ASCII and [target] the path and query, percent-encoded,
 * always starting with `/`. The fragment is dropped, since it never reaches the server.
 *
 * Parsing is strict on purpose, so the address checked here is the address the client connects to:
 * anything a URL parser might read two ways, such as a backslash, a user name, a percent-encoded or
 * numeric host, or a port written as `0443`, is refused rather than repaired.
 */
internal class ImageAddress private constructor(
    val host: String,
    val target: String,
) {
    /** The address as the request sends it, without the default port. */
    val text: String get() = "https://$host$target"

    override fun toString(): String = text

    /**
     * Where a redirect's [location] points from this address, or null when it breaks a rule. A
     * relative location keeps this host; an absolute one is checked like a new address, so a redirect
     * can neither drop to `http` nor change the port.
     */
    fun redirect(location: String): ImageAddress? {
        val trimmed = location.trim(' ', '\t')
        return when {
            trimmed.isEmpty() -> null
            SCHEME.containsMatchIn(trimmed) -> parse(trimmed)
            trimmed.startsWith("//") -> parse("https:$trimmed")
            trimmed.startsWith("/") -> parse("https://$host$trimmed")
            trimmed.startsWith("?") -> parse("https://$host${target.substringBefore('?')}$trimmed")
            trimmed.startsWith("#") -> this
            else -> parse("https://$host${target.substringBefore('?').substringBeforeLast('/')}/$trimmed")
        }
    }

    companion object {
        /** [raw] as an image address the relay route may request, or null when it breaks a rule. */
        fun parse(raw: String): ImageAddress? {
            val rest =
                raw
                    .takeIf { it.length <= MAX_ADDRESS_CHARS && it.none(::isForbiddenChar) }
                    ?.takeIf { it.startsWith(HTTPS_PREFIX, ignoreCase = true) }
                    ?.substring(HTTPS_PREFIX.length)
                    ?: return null
            val authorityEnd =
                rest.indexOfFirst { it == '/' || it == '?' || it == '#' }.takeIf { it >= 0 } ?: rest.length
            val host = hostOf(rest.substring(0, authorityEnd))
            val target = targetOf(rest.substring(authorityEnd).substringBefore('#'))
            return if (host != null && target != null) ImageAddress(host, target) else null
        }
    }
}

/**
 * The host of [authority] when it names a public DNS host on port 443, with no user name. A host
 * outside ASCII is refused rather than converted, since no IDNA mapping runs here; punycode passes.
 */
private fun hostOf(authority: String): String? {
    if ('@' in authority || authority.startsWith('[') || authority.any { it.code >= ASCII_LIMIT }) return null
    val host = authority.substringBefore(':').lowercase()
    val port = authority.substringAfter(':', missingDelimiterValue = DEFAULT_PORT)
    return host.takeIf { port == DEFAULT_PORT && isPublicHostName(it) }
}

/**
 * Whether [host] is a DNS name with at least two labels that is not a numeric IPv4 form and not a
 * name reserved for local networks. The last label must start with a letter, which refuses every
 * IPv4 spelling a URL parser accepts, such as `127.1`, `2130706433`, `0x7f.1`, and `017700000001`.
 */
private fun isPublicHostName(host: String): Boolean {
    val labels = host.split('.')
    return host.length <= MAX_HOST_CHARS &&
        labels.size >= 2 &&
        labels.all(HOST_LABEL::matches) &&
        TOP_LEVEL_LABEL.matches(labels.last()) &&
        LOCAL_SUFFIXES.none { host == it || host.endsWith(".$it") }
}

/** [rest] as an encoded path and query starting with `/`, or null when it has a character no URL may hold. */
private fun targetOf(rest: String): String? {
    if (rest.any { it == '\\' }) return null
    val path = if (rest.startsWith('/')) rest else "/$rest"
    return buildString {
        path.forEach { char ->
            if (char.code < ASCII_LIMIT) {
                append(char)
            } else {
                char.toString().encodeToByteArray().forEach(::appendEncoded)
            }
        }
    }
}

private fun StringBuilder.appendEncoded(byte: Byte) {
    val value = byte.toInt() and BYTE_MASK
    append('%').append(HEX[value shr NIBBLE_BITS]).append(HEX[value and NIBBLE_MASK])
}

/** Spaces and control characters, which browsers strip or repair in ways other parsers do not. */
private fun isForbiddenChar(char: Char): Boolean = char.code <= SPACE_CODE || char.code == DELETE_CODE

private const val HTTPS_PREFIX = "https://"
private const val DEFAULT_PORT = "443"

/** The longest address the relay route requests; anything longer is not an image a sender needs. */
internal const val MAX_ADDRESS_CHARS = 4096
private const val MAX_HOST_CHARS = 253
private const val ASCII_LIMIT = 0x80
private const val SPACE_CODE = 0x20
private const val DELETE_CODE = 0x7F
private const val BYTE_MASK = 0xFF
private const val NIBBLE_BITS = 4
private const val NIBBLE_MASK = 0xF
private const val HEX = "0123456789ABCDEF"

private val SCHEME = Regex("""^[a-zA-Z][a-zA-Z0-9+.-]*:""")
private val HOST_LABEL = Regex("""[a-z0-9_](?:[a-z0-9_-]{0,61}[a-z0-9_])?""")
private val TOP_LEVEL_LABEL = Regex("""[a-z](?:[a-z0-9-]{0,61}[a-z0-9])?""")

/** Names that resolve only on the device or its local network (RFC 6761, RFC 6762, RFC 8375). */
private val LOCAL_SUFFIXES =
    listOf(
        "localhost",
        "local",
        "internal",
        "arpa",
        "lan",
        "home",
        "corp",
        "intranet",
        "localdomain",
        "onion",
        "invalid",
    )
