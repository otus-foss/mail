package com.otusfoss.mail.feature.read.domain

internal fun sentenceRanges(
    line: String,
    offset: Int,
): List<HighlightRange> =
    buildList {
        var start = 0
        for (index in line.indices) {
            if (index < start || line[index].isWhitespace()) continue
            while (line[start].isWhitespace()) start++
            if (index == line.lastIndex || line.endsSentence(index)) {
                val end = index + 1
                add(HighlightRange(offset + start, offset + end))
                start = end
            }
        }
        while (start < line.length && line[start].isWhitespace()) start++
        if (start < line.length) add(HighlightRange(offset + start, offset + line.trimEnd().length))
    }

private fun String.endsSentence(at: Int): Boolean {
    if (this[at] !in ".!?。！？" || !this[at + 1].isWhitespace()) return false
    return this[at] != '.' || endsWithPeriod(at)
}

private const val MONTH_WINDOW = 15
private const val PREFIX_WINDOW = 5
private const val CONTEXT_WINDOW = 24

private fun String.endsWithPeriod(at: Int): Boolean {
    val month =
        getOrNull(at - 1)?.isDigit() == true &&
            MONTH.containsMatchIn(substring(at + 1, minOf(length, at + MONTH_WINDOW)))
    val prefix = substring(maxOf(0, at - PREFIX_WINDOW), at).substringAfterLast(' ').lowercase()
    if (month || prefix in ABBREVIATIONS) return false
    val context = substring(maxOf(0, at - CONTEXT_WINDOW), at)
    return prefix.length > 1 || (SHORT_END.containsMatchIn(context) && getOrNull(at + 2)?.isUpperCase() == true)
}

private val SHORT_END =
    Regex(
        """(?:\d\s*[hHmM]|\b(?:room|raum|gate|quai|salle|binario|guichet|steig)\s+[\dA-Z])$""",
        RegexOption.IGNORE_CASE,
    )

private val MONTH =
    Regex("""^\s*(?:jan|feb|mar|mär|mai|may|apr|jun|jul|aug|sep|oct|okt|nov|dez|dec)""", RegexOption.IGNORE_CASE)

private val ABBREVIATIONS = setOf("dr", "mr", "ms", "mrs", "prof", "e.g", "i.e", "z.b", "bzw", "nr", "ca")
