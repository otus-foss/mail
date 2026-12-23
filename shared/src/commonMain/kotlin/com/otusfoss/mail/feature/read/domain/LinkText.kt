package com.otusfoss.mail.feature.read.domain

import com.otusfoss.core.avatar.WebSite

/**
 * The web address that a link's visible [text] is, or null when it is anything else, such as
 * "Click here", a version number, or an email address. Characters without a shape, and the spaces,
 * quotes, and punctuation around the address, do not count. Without `http`, text is an address
 * when its host ends like a real one, which [site] knows.
 */
internal suspend fun shownAddress(
    text: String,
    site: suspend (String) -> WebSite?,
): WebAddress? {
    val shown = trimmedAddress(text)
    return when {
        shown.isEmpty() || shown.any(Char::isWhitespace) -> null
        HAS_SCHEME.containsMatchIn(shown) -> webAddress(shown)
        else -> bareAddress(shown, site)
    }
}

/** The web address that [shown] is without a scheme, or null when it does not end like a real one. */
private suspend fun bareAddress(
    shown: String,
    site: suspend (String) -> WebSite?,
): WebAddress? {
    val address = webAddress(ASSUMED_SCHEME + shown)?.takeIf { !it.hasUser } ?: return null
    val counts =
        if (isIpAddress(address.host)) {
            // Alone, four numbers are as likely a version.
            address.hasMore && DOTTED_QUAD.matches(address.text.substring(address.written))
        } else {
            site(address.host.removeSuffix("."))?.known == true && !isFileName(address)
        }
    return address.takeIf { counts }?.withoutScheme()
}

/** This address without the scheme that the text did not have. */
private fun WebAddress.withoutScheme(): WebAddress {
    val cut = ASSUMED_SCHEME.length
    return WebAddress(text.drop(cut), host, written.first - cut..written.last - cut, hasMore, hasUser)
}

private fun isFileName(address: WebAddress): Boolean =
    !address.hasMore && !address.host.startsWith("www.") && address.host.substringAfterLast('.') in FILE_ENDINGS

private fun trimmedAddress(text: String): String {
    val visible = text.filterIndexed { index, char -> !isInvisible(char) && !isTag(text, index) }
    val start = visible.trimStart { it.isWhitespace() || it in OPENING }
    // A closing bracket belongs to an IPv6 address unless one opened before the address.
    val closing = if (visible.length > start.length && '[' in visible.dropLast(start.length)) "$CLOSING]" else CLOSING
    return start.trimEnd { it.isWhitespace() || it in closing }
}

/** Whether [char] takes no space and draws nothing, such as a soft hyphen or a zero-width space. */
internal fun isInvisible(char: Char): Boolean =
    char.category == CharCategory.FORMAT || char in OTHER_INVISIBLE || char in VARIATION_SELECTORS ||
        (char.isISOControl() && !char.isWhitespace())

/** Whether the character at [index] of [text] is half of a tag character, U+E0000 to U+E0FFF, which never draws. */
private fun isTag(
    text: String,
    index: Int,
): Boolean = text[index] == TAG_HIGH_SURROGATE || (index > 0 && text[index - 1] == TAG_HIGH_SURROGATE)

private const val TAG_HIGH_SURROGATE = '\uDB40'

/** The grapheme joiner and the Hangul fillers, which are letters to Unicode. */
private const val OTHER_INVISIBLE = "\u034F\u115F\u1160\u3164\uFFA0"
private val VARIATION_SELECTORS = '\uFE00'..'\uFE0F'

private const val QUOTES = "\"'`\u2018\u2019\u201A\u201C\u201D\u201E\u00AB\u00BB\u2039\u203A"
private const val OPENING = "$QUOTES<([\u2192\u2022-"
private const val CLOSING = "$QUOTES>).,;:!?\u2192"

private const val ASSUMED_SCHEME = "https://"
private val HAS_SCHEME = Regex("^https?:", RegexOption.IGNORE_CASE)
private val DOTTED_QUAD = Regex("""\d{1,3}(?:\.\d{1,3}){3}""")

/**
 * Top-level domains that are more often the ending of a file in a mail, such as the `README.md` or
 * `report.zip` that code and file services link. Every entry hides a mismatch whose text is a bare
 * domain, so endings that many real sites use, such as `.pl` and `.ai`, stay out.
 */
private val FILE_ENDINGS = setOf("md", "mov", "ps", "py", "rs", "sh", "zip")
