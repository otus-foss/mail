package com.otusfoss.mail.core.messages.data

/**
 * The character reference at [start], such as `&amp;` or `&#233;`, with the index after it; null
 * when none is there. The `&` itself is at [start].
 */
internal fun String.referenceAt(start: Int): Pair<String, Int>? =
    if (getOrNull(start + 1) == '#') numericReference(start) else namedReference(start)

/** This text with its character references decoded, such as the value of an attribute. */
internal fun String.decodeReferences(): String {
    if ('&' !in this) return this
    return buildString {
        var index = 0
        while (index < this@decodeReferences.length) {
            val reference = if (this@decodeReferences[index] == '&') referenceAt(index) else null
            append(reference?.first ?: this@decodeReferences[index])
            index = reference?.second ?: (index + 1)
        }
    }
}

/** A named reference such as `&amp;`. Only a known name that ends in `;` counts, so `&b=2` in a link stays. */
private fun String.namedReference(start: Int): Pair<String, Int>? {
    val end =
        (start + 1..minOf(lastIndex, start + LONGEST_NAME + 1))
            .firstOrNull { !this[it].isLetterOrDigit() }
            ?.takeIf { this[it] == ';' } ?: return null
    return NAMED_REFERENCES[substring(start + 1, end)]?.let { it to end + 1 }
}

/** A numeric reference such as `&#233;` or `&#xE9;`, which browsers also read without the `;`. */
private fun String.numericReference(start: Int): Pair<String, Int>? {
    val hex = getOrNull(start + 2)?.lowercaseChar() == 'x'
    val radix = if (hex) HEX else DECIMAL
    val digitsStart = start + if (hex) "&#x".length else "&#".length
    val digitsEnd = (digitsStart until length).firstOrNull { this[it].digitToIntOrNull(radix) == null } ?: length
    if (digitsEnd == digitsStart) return null
    val digits = substring(digitsStart, digitsEnd).trimStart('0')
    val code = digits.takeIf { it.length <= MAX_DIGITS }?.toIntOrNull(radix) ?: 0
    return codePointText(code) to if (getOrNull(digitsEnd) == ';') digitsEnd + 1 else digitsEnd
}

private const val DECIMAL = 10
private const val HEX = 16
private const val MAX_DIGITS = 8

/** The Latin-1 letters from U+00C0 on, in code order, which German, French, and Italian mail writes by name. */
private val LATIN_LETTERS =
    (
        "Agrave Aacute Acirc Atilde Auml Aring AElig Ccedil Egrave Eacute Ecirc Euml Igrave Iacute Icirc Iuml " +
            "ETH Ntilde Ograve Oacute Ocirc Otilde Ouml times Oslash Ugrave Uacute Ucirc Uuml Yacute THORN szlig " +
            "agrave aacute acirc atilde auml aring aelig ccedil egrave eacute ecirc euml igrave iacute icirc iuml " +
            "eth ntilde ograve oacute ocirc otilde ouml divide oslash ugrave uacute ucirc uuml yacute thorn yuml"
    ).split(' ')
        .mapIndexed { index, name -> name to Char(FIRST_LATIN_LETTER + index).toString() }

private const val FIRST_LATIN_LETTER = 0xC0

/** The named references mail commonly uses; a no-break space reads as a plain space. */
private val NAMED_REFERENCES =
    LATIN_LETTERS.toMap() +
        mapOf(
            "amp" to "&",
            "lt" to "<",
            "gt" to ">",
            "quot" to "\"",
            "apos" to "'",
            "nbsp" to " ",
            "ensp" to " ",
            "emsp" to " ",
            "thinsp" to " ",
            "shy" to "",
            "zwnj" to "\u200C",
            "zwj" to "\u200D",
            "copy" to "\u00A9",
            "reg" to "\u00AE",
            "trade" to "\u2122",
            "deg" to "\u00B0",
            "middot" to "\u00B7",
            "bull" to "\u2022",
            "hellip" to "\u2026",
            "ndash" to "\u2013",
            "mdash" to "\u2014",
            "lsquo" to "\u2018",
            "rsquo" to "\u2019",
            "ldquo" to "\u201C",
            "rdquo" to "\u201D",
            "laquo" to "\u00AB",
            "raquo" to "\u00BB",
            "euro" to "\u20AC",
            "pound" to "\u00A3",
            "cent" to "\u00A2",
            "yen" to "\u00A5",
            "OElig" to "\u0152",
            "oelig" to "\u0153",
        )

private val LONGEST_NAME = NAMED_REFERENCES.keys.maxOf { it.length }
