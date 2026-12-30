package com.otusfoss.mail.feature.read.domain

internal class Phrase(
    val range: HighlightRange,
    val words: Int,
    val score: Int,
)
