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
                    index += this[index].codeUnits()
                    letters++
                }
                count += (letters + 1) / 2
            }

            char.isWordChar() -> {
                count++
                index = wordEnd(index)
            }

            else -> {
                index++
            }
        }
    }
    return count
}

private fun Char.codeUnits() = if (isHighSurrogate()) 2 else 1

private fun String.wordEnd(start: Int): Int {
    var index = start + 1
    if (isWebLink(start)) {
        while (index < length && !this[index].isWhitespace()) index++
    } else {
        while (index < length && inWord(index)) index++
    }
    return index
}

private fun String.isWebLink(index: Int): Boolean =
    startsWith("https://", index, ignoreCase = true) || startsWith("http://", index, ignoreCase = true) ||
        startsWith("www.", index, ignoreCase = true) || startsWith("mailto:", index, ignoreCase = true)

private fun String.inWord(at: Int): Boolean {
    val char = this[at]
    if (isContinuousAt(at)) return false
    return char.isWordChar() ||
        (char in "'’-‐.:/_" && getOrNull(at + 1)?.isWordChar() == true && !isContinuousAt(at + 1))
}

private fun Char.isWordChar(): Boolean =
    isLetterOrDigit() || category == CharCategory.NON_SPACING_MARK || category == CharCategory.COMBINING_SPACING_MARK ||
        category == CharCategory.OTHER_NUMBER || category == CharCategory.LETTER_NUMBER

private fun String.isContinuousAt(at: Int): Boolean {
    val char = this[at]
    if (char.isHighSurrogate()) {
        val low = getOrNull(at + 1)
        return char in '\uD840'..'\uD87D' && low != null && low.isLowSurrogate() &&
            (char != '\uD87D' || low <= '\uDE1F')
    }
    return char in '\u3040'..'\u30FF' || char in '\u3400'..'\u4DBF' || char in '\u4E00'..'\u9FFF' ||
        char in '\uF900'..'\uFAFF' || char in '\u0E00'..'\u0EFF' || char in '\u1780'..'\u17FF' ||
        char in '\u1000'..'\u109F' || char in '\u31F0'..'\u31FF' || char in '\uFF66'..'\uFF9F'
}
