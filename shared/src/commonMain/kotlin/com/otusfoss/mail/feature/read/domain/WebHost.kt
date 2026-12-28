package com.otusfoss.mail.feature.read.domain

import com.otusfoss.mail.core.text.composed
import com.otusfoss.mail.core.text.punycodeLabel

/**
 * [written], the host part of a web address, as a browser reads it by the WHATWG URL rules:
 * percent-decoded, in lower case, with its international labels in Punycode, and an IPv4 address in
 * any notation as four numbers. Null when a browser would refuse it.
 */
internal fun browserHost(written: String): String? =
    if (written.startsWith('[')) {
        written.lowercase().takeIf { it.endsWith(']') && it.all(::isInIpv6) }
    } else {
        percentDecoded(written)?.let(::namedHost)
    }

private fun namedHost(name: String): String? {
    val labels =
        name
            .mapNotNull(::hostChar)
            .joinToString("")
            .lowercase()
            .composed()
            .split('.')
    val host = labels.map { asciiLabel(it) ?: return null }.joinToString(".")
    return when {
        host.isEmpty() || host.any(::isForbidden) -> null
        endsInNumber(host) -> ipv4(host)
        else -> host
    }
}

/** [label], one part of a host name, as a browser sends it; null when no host name has room for it. */
private fun asciiLabel(label: String): String? =
    if (label.all { it.code < FIRST_NON_ASCII }) label else punycodeLabel(label)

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

/**
 * [char] as a host name spells it: full-width forms become ASCII, and characters without a shape
 * go. Control characters stay, because a browser refuses a host that has one.
 */
private fun hostChar(char: Char): Char? =
    when {
        isDot(char) -> '.'
        char in FULL_WIDTH -> char - FULL_WIDTH_SHIFT
        isInvisible(char) && !char.isISOControl() -> null
        else -> char
    }

/** Whether [char] ends a label of a host name, as the full stops of other scripts do too. */
internal fun isDot(char: Char): Boolean = char == '.' || char in DOTS

/** The WHATWG rules' forbidden domain code points. */
private fun isForbidden(char: Char): Boolean = char <= ' ' || char == '\u007F' || char in "#/:<>?@[\\]^|%"

private val PERCENT_OR_TEXT = Regex("%([0-9a-fA-F]{2})|[^%]+|%")

private val FULL_WIDTH = '\uFF01'..'\uFF5E'
private const val FULL_WIDTH_SHIFT = 0xFEE0

/** The other full stops that a browser reads as the dot between labels. */
private const val DOTS = "\u3002\uFF0E\uFF61"

private const val HEX = 16
private const val FIRST_NON_ASCII = 0x80
