package com.otusfoss.mail.core.messages.data

/**
 * Whether [text] is one emoji, such as 👍, ❤️, 🇨🇭, or 👩🏽‍💻, and nothing else. Every code point must
 * be in a block emoji come from, or join or modify one, so letters of any script, even styled ones
 * such as 𝐒 or Ⓗ, are left out. Exactly one emoji may start: a flag's two regional indicators and
 * the parts a zero-width joiner adds count as one, so "👍👍👍" is not one.
 */
internal fun isOneEmoji(text: String): Boolean {
    val points = text.unicodePoints()
    if (points.isEmpty() || points.size > MAX_CODE_POINTS || !points.all(::isEmojiCodePoint)) return false
    val regional = points.count { it in REGIONAL_INDICATORS }
    val started = points.filterIndexed { index, point -> startsEmoji(point, points.getOrNull(index - 1)) }
    return started.size + (regional + 1) / 2 == 1
}

private fun startsEmoji(
    point: Int,
    previous: Int?,
): Boolean = point !in REGIONAL_INDICATORS && point !in MODIFIERS && !point.isJoiner() && previous != ZERO_WIDTH_JOINER

private fun isEmojiCodePoint(point: Int): Boolean =
    EMOJI_BLOCKS.any { point in it } || point in SINGLE_EMOJI || point.isJoiner() || point in MODIFIERS

private fun Int.isJoiner(): Boolean =
    this == ZERO_WIDTH_JOINER || this == TEXT_STYLE || this == EMOJI_STYLE || this == KEYCAP || this in TAGS

private fun String.unicodePoints(): List<Int> {
    val text = this
    return buildList {
        var index = 0
        while (index < text.length) {
            val high = text[index]
            val low = text.getOrNull(index + 1)
            if (high.isHighSurrogate() && low != null && low.isLowSurrogate()) {
                add(((high.code - HIGH_START) shl SURROGATE_BITS) + (low.code - LOW_START) + SUPPLEMENTARY_START)
                index += 2
            } else {
                add(high.code)
                index++
            }
        }
    }
}

/** Pictographs, emoticons, transport, flags, and the symbol and dingbat blocks with emoji in them. */
private val EMOJI_BLOCKS = codeRanges("1F000-1FAFF 2600-27BF 2300-23FF 2B00-2BFF 2190-21FF 25A0-25FF")

/** Emoji alone among text characters: ©, ®, ‼, ⁉, ™, ℹ, Ⓜ, ⤴, ⤵, 〰, 〽, ㊗, ㊙. */
private val SINGLE_EMOJI = codeRanges("A9 AE 203C 2049 2122 2139 24C2 2934 2935 3030 303D 3297 3299").map { it.first }

private val REGIONAL_INDICATORS = codeRanges("1F1E6-1F1FF").single()

/** The five skin tones. */
private val MODIFIERS = codeRanges("1F3FB-1F3FF").single()

/** The tags that spell a subdivision flag, such as Scotland's. */
private val TAGS = codeRanges("E0020-E007F").single()

/** Code point ranges written as hex, such as `2600-27BF`, or one code point, such as `A9`. */
private fun codeRanges(hex: String): List<IntRange> =
    hex.split(' ').map { range ->
        val (first, last) = range.split('-').let { it.first() to it.last() }
        first.toInt(HEX)..last.toInt(HEX)
    }

private const val ZERO_WIDTH_JOINER = 0x200D
private const val TEXT_STYLE = 0xFE0E
private const val EMOJI_STYLE = 0xFE0F
private const val KEYCAP = 0x20E3

/** A family with skin tones takes 11 code points; a subdivision flag 7. */
private const val MAX_CODE_POINTS = 16

private const val HEX = 16
private const val HIGH_START = 0xD800
private const val LOW_START = 0xDC00
private const val SURROGATE_BITS = 10
private const val SUPPLEMENTARY_START = 0x10000
