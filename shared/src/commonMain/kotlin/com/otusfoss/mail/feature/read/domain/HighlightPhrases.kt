package com.otusfoss.mail.feature.read.domain

import com.otusfoss.mail.core.settings.domain.HighlightAmount

internal suspend fun highlightPhrases(
    body: HighlightBody,
    minimumWords: Int,
    densityPercent: Int,
): List<HighlightRange> {
    if (minimumWords < 0 || densityPercent !in AMOUNTS) return emptyList()
    return body
        .prepareText()
        ?.takeIf { it.words >= minimumWords }
        ?.let { input ->
            body.phrases(input).selectPhrases(body.text, input.words, densityPercent)
        }.orEmpty()
}

internal fun List<Phrase>.selectPhrases(
    text: String,
    words: Int,
    densityPercent: Int,
): List<HighlightRange> {
    val seen = mutableSetOf<String>()
    val ranked =
        filter { it.score >= MIN_SCORE }
            .sortedByDescending { it.score }
            .filter { seen.add(text.substring(it.range.start, it.range.endExclusive).lowercase()) }
            .groupBy { text.lastIndexOf('\n', it.range.start) }
            .values
            .flatMap { paragraph -> paragraph.withIndex() }
            .sortedWith(compareBy<IndexedValue<Phrase>> { it.index }.thenByDescending { it.value.score })
            .map { it.value }
    val chosen = mutableListOf<HighlightRange>()
    var used = 0
    // Replaying earlier budgets keeps a longer phrase from displacing a shorter one.
    for (percent in AMOUNTS) {
        if (percent > densityPercent) break
        val budget = words * percent / PERCENT_SCALE
        for (phrase in ranked) {
            if (chosen.size == HIGHLIGHT_PHRASE_LIMIT) break
            if (used + phrase.words <= budget && phrase.range !in chosen) {
                chosen.add(phrase.range)
                used += phrase.words
            }
        }
    }
    return chosen.sortedBy { it.start }
}

private const val PERCENT_SCALE = 100
private const val MIN_SCORE = 1100
internal const val HIGHLIGHT_PHRASE_LIMIT = 4
private val AMOUNTS = HighlightAmount.entries.map { it.densityPercent }
