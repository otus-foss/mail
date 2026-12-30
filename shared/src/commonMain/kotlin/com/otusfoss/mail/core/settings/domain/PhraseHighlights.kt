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
    MediumAndLong(75),
    Long(150),
    VeryLong(300),
}

/** An upper bound on meaningful words. A phrase must fit in full. */
enum class HighlightAmount(
    val densityPercent: Int,
) {
    Less(8),
    Balanced(15),
    More(25),
}
