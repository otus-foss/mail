package com.otusfoss.mail.feature.read.domain

/** Keep punctuation that joins a word, and count a pasted link once. */
internal fun String.wordCount(): Int {
    var index = 0
    var count = 0
    while (index < length) {
        val char = this[index]
        when {
            isContinuousAt(index) -> {
                var letters = 0
                while (index < length && isContinuousAt(index)) {
                    index += if (this[index].isHighSurrogate()) 2 else 1
                    letters++
                }
                count += (letters + 1) / 2
            }

            char.isWordChar() -> {
                count++
                if (isWebLink(index)) {
                    while (index < length && !this[index].isWhitespace()) index++
                } else {
                    index++
                    while (index < length && inWord(index)) index++
                }
            }

            else -> {
                index++
            }
        }
    }
    return count
}

private fun String.isWebLink(index: Int): Boolean =
    startsWith("https://", index, ignoreCase = true) || startsWith("http://", index, ignoreCase = true) ||
        startsWith("www.", index, ignoreCase = true) || startsWith("mailto:", index, ignoreCase = true)

private fun String.inWord(at: Int): Boolean {
    val char = this[at]
    if (isContinuousAt(at)) return false
    if (char.isWordChar()) return true
    return char in "'’-‐.:/_" && getOrNull(at + 1)?.isWordChar() == true && !isContinuousAt(at + 1)
}

private fun Char.isWordChar(): Boolean =
    isLetterOrDigit() || category == CharCategory.NON_SPACING_MARK || category == CharCategory.COMBINING_SPACING_MARK ||
        category == CharCategory.OTHER_NUMBER || category == CharCategory.LETTER_NUMBER

private fun String.isContinuousAt(at: Int): Boolean {
    val char = this[at]
    if (char < '\u0E00') return false
    if (char.isHighSurrogate()) {
        val low = getOrNull(at + 1)?.takeIf { it.isLowSurrogate() } ?: return false
        val point = 0x10000 + (char.code - 0xD800) * 1024 + low.code - 0xDC00
        return point in 0x20000..0x2FA1F
    }
    return char in '\u3040'..'\u30FF' || char in '\u3400'..'\u4DBF' || char in '\u4E00'..'\u9FFF' ||
        char in '\uF900'..'\uFAFF' || char in '\u0E00'..'\u0EFF' || char in '\u1780'..'\u17FF' ||
        char in '\u1000'..'\u109F' || char in '\u31F0'..'\u31FF' || char in '\uFF66'..'\uFF9F'
}
