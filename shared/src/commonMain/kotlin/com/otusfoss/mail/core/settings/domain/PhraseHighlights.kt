package com.otusfoss.mail.core.settings.domain

data class PhraseHighlights(
    val length: HighlightLength = HighlightLength.Off,
    val amount: HighlightAmount = HighlightAmount.Balanced,
) {
    companion object {
        val Off = PhraseHighlights()
    }
}

/** Zero allows a short message. A null minimum skips the reader. */
enum class HighlightLength(
    val minimumWords: Int?,
) {
    Off(null),
    All(0),
    MediumAndLong(MEDIUM_AND_LONG_WORDS),
    Long(LONG_WORDS),
    VeryLong(VERY_LONG_WORDS),
}

/** An upper bound on meaningful words. A phrase must fit in full. */
enum class HighlightAmount(
    val densityPercent: Int,
) {
    Less(LESS_PERCENT),
    Balanced(BALANCED_PERCENT),
    More(MORE_PERCENT),
}

private const val MEDIUM_AND_LONG_WORDS = 75

private const val LONG_WORDS = 150

private const val VERY_LONG_WORDS = 300

private const val LESS_PERCENT = 8

private const val BALANCED_PERCENT = 15

private const val MORE_PERCENT = 25
