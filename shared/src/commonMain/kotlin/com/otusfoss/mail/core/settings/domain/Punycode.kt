package com.otusfoss.mail.core.settings.domain

/**
 * A host name label that holds letters outside ASCII, in its `xn--` form (RFC 3492), or null when
 * it is no label: it holds a lone surrogate, a character that is neither a letter, a digit, nor a
 * hyphen, or more characters than a label has room for. Beyond the basic plane, where Kotlin
 * knows no character classes, only the planes that hold scripts are accepted: not the unassigned
 * planes, tags and variation selectors, private use, or noncharacters. Case is the caller's to
 * fold; nothing else of IDNA's mapping is applied.
 */
internal fun punycodeLabel(label: String): String? {
    val points = label.unicodePoints()?.takeIf { it.size <= MAX_POINTS && it.all(::isLabelPoint) } ?: return null
    return punycode(points)?.let { ACE_PREFIX + it }
}

private fun isLabelPoint(point: Int): Boolean =
    when {
        point < SUPPLEMENTARY_START -> point.toChar().let { it == '-' || it.isLetterOrDigit() }
        else -> point < FIRST_UNASSIGNED_PLANE && point and PLANE_MASK < FIRST_NONCHARACTER
    }

/** The Unicode code points of this text, joining each surrogate pair; null when a surrogate stands alone. */
private fun String.unicodePoints(): List<Int>? {
    val points = mutableListOf<Int>()
    var index = 0
    while (index < length) {
        val char = this[index]
        val low = getOrNull(index + 1)
        when {
            !char.isSurrogate() -> points += char.code
            char.isHighSurrogate() && low?.isLowSurrogate() == true -> points += supplementary(char, low)
            else -> return null
        }
        index += if (char.isSurrogate()) 2 else 1
    }
    return points
}

private fun supplementary(
    high: Char,
    low: Char,
): Int = SUPPLEMENTARY_START + ((high - Char.MIN_HIGH_SURROGATE) shl SURROGATE_BITS) + (low - Char.MIN_LOW_SURROGATE)

/** [label] as Punycode (RFC 3492, section 6.3), without the prefix; null if a delta would overflow. */
private fun punycode(label: List<Int>): String? {
    val basic = label.filter { it < FIRST_NON_ASCII }
    val text = StringBuilder(basic.map(Int::toChar).joinToString(""))
    if (basic.isNotEmpty()) text.append('-')
    var current = FIRST_NON_ASCII
    var delta = 0L
    var bias = INITIAL_BIAS
    var handled = basic.size
    while (handled < label.size) {
        val next = label.filter { it >= current }.min()
        delta += (next - current).toLong() * (handled + 1)
        current = next
        for (point in label) {
            if (point < current) delta++
            if (delta > Int.MAX_VALUE) return null
            if (point != current) continue
            text.appendDelta(delta.toInt(), bias)
            bias = adaptedBias(delta.toInt(), handled + 1, first = handled == basic.size)
            delta = 0
            handled++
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

private const val ACE_PREFIX = "xn--"

// A 63-character label has room for the prefix and, at best, one character per code point.
private const val MAX_POINTS = 59
private const val FIRST_NON_ASCII = 0x80
private const val SUPPLEMENTARY_START = 0x10000
private const val SURROGATE_BITS = 10

// Planes 1 to 3 hold scripts and ideographs; 4 to 13 are unassigned, 14 holds tags, 15 and 16 are private.
private const val FIRST_UNASSIGNED_PLANE = 0x40000
private const val PLANE_MASK = 0xFFFF
private const val FIRST_NONCHARACTER = 0xFFFE

// Punycode's parameters (RFC 3492, section 5).
private const val BASE = 36
private const val T_MIN = 1
private const val T_MAX = 26
private const val SKEW = 38
private const val DAMP = 700
private const val INITIAL_BIAS = 72
private const val LETTERS = 26
