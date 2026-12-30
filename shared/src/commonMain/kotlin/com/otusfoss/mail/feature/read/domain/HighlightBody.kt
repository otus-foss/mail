package com.otusfoss.mail.feature.read.domain

/** UTF-16 offsets in the exact string that the Read view displays. */
internal data class HighlightRange(
    val start: Int,
    val endExclusive: Int,
)

internal data class HighlightBody(
    val text: String,
    val excluded: List<HighlightRange> = emptyList(),
    val links: List<HighlightRange> = emptyList(),
    val emphasis: List<HighlightRange> = emptyList(),
)
