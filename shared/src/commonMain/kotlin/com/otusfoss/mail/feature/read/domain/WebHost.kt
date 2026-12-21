package com.otusfoss.mail.feature.read.domain

/**
 * [written], the host part of a web address, as a browser reads it by the WHATWG URL rules:
 * percent-decoded, in lower case, with its international labels in Punycode, and an IPv4 address in
 * any notation as four numbers. Null when a browser would refuse it.
 */
internal fun browserHost(written: String): String? {
    if (written.startsWith('[')) return written.lowercase().takeIf { it.endsWith(']') && it.all(::isInIpv6) }
    val name = percentDecoded(written) ?: return null
    val host =
        name
            .mapNotNull(::hostChar)
            .joinToString("")
            .lowercase()
            .split('.')
            .joinToString(".", transform = ::asciiLabel)
    return when {
        host.isEmpty() || host.any(::isForbidden) -> null
        endsInNumber(host) -> ipv4(host)
        else -> host
    }
}

/** Whether [host], from [browserHost], is an IP address, which has no registrable domain. */
internal fun isIpAddress(host: String): Boolean = host.startsWith('[') || endsInNumber(host)

private fun isInIpv6(char: Char): Boolean = char in "[]:." || char in '0'..'9' || char in 'a'..'f'

private fun percentDecoded(host: String): String? {
    if ('%' !in host) return host
    val bytes =
        PERCENT_OR_TEXT
            .findAll(host)
            .flatMap { part ->
                val hex = part.groupValues[1]
                if (hex.isEmpty()) part.value.encodeToByteArray().asList() else listOf(hex.toInt(HEX).toByte())
            }.toList()
    return runCatching { bytes.toByteArray().decodeToString(throwOnInvalidSequence = true) }.getOrNull()
}

/** [char] as a host name spells it: full-width forms become ASCII, and characters without a shape go. */
private fun hostChar(char: Char): Char? =
    when {
        isDot(char) -> '.'
        char in FULL_WIDTH -> char - FULL_WIDTH_SHIFT
        isInvisible(char) -> null
        else -> char
    }

/** Whether [char] ends a label of a host name, as the full stops of other scripts do too. */
internal fun isDot(char: Char): Boolean = char == '.' || char in DOTS

/** The WHATWG rules' forbidden domain code points. */
private fun isForbidden(char: Char): Boolean = char <= ' ' || char == '\u007F' || char in "#/:<>?@[\\]^|%"

private fun endsInNumber(host: String): Boolean {
    val last = host.removeSuffix(".").substringAfterLast('.')
    return last.isNotEmpty() && (last.all { it in '0'..'9' } || HEX_NUMBER.matches(last))
}

/** The four numbers of an IPv4 address, whose last part fills all the bytes the parts before it leave. */
private fun ipv4(host: String): String? {
    val parts = host.removeSuffix(".").split('.').map { ipv4Number(it) ?: return null }
    if (parts.size > IPV4_BYTES || parts.dropLast(1).any { it > BYTE_MAX }) return null
    val room = BYTE_BITS * (IPV4_BYTES - parts.size + 1)
    if (parts.last() >= 1L shl room) return null
    val address =
        parts.dropLast(1).foldIndexed(parts.last()) { index, sum, part ->
            sum + (part shl (BYTE_BITS * (IPV4_BYTES - 1 - index)))
        }
    return (IPV4_BYTES - 1 downTo 0).joinToString(".") { "${(address shr (BYTE_BITS * it)) and BYTE_MAX}" }
}

/** A part of an IPv4 address, which `0x` makes hexadecimal and another leading zero octal. */
private fun ipv4Number(part: String): Long? =
    when {
        HEX_NUMBER.matches(part) -> part.drop(2).ifEmpty { "0" }.toLongOrNull(HEX)
        part.length > 1 && part.startsWith('0') -> part.toLongOrNull(OCTAL)
        else -> part.toLongOrNull()
    }

private val PERCENT_OR_TEXT = Regex("%([0-9a-fA-F]{2})|[^%]+|%")
private val HEX_NUMBER = Regex("0x[0-9a-f]*")

private val FULL_WIDTH = '\uFF01'..'\uFF5E'
private const val FULL_WIDTH_SHIFT = 0xFEE0

/** The other full stops that a browser reads as the dot between labels. */
private const val DOTS = "\u3002\uFF0E\uFF61"

private const val HEX = 16
private const val OCTAL = 8
private const val IPV4_BYTES = 4
private const val BYTE_BITS = 8
private const val BYTE_MAX = 0xFFL
