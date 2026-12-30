package com.otusfoss.mail.feature.read.presentation.components

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.style.ResolvedTextDirection
import com.otusfoss.mail.feature.read.domain.HighlightRange

/** Selection paths fill the rest of a wrapped line. Measure only the glyphs on each line. */
internal fun TextLayoutResult.phraseOutline(
    mark: HighlightRange,
    padding: Float,
    radius: Float,
): Path {
    val path = Path()
    val first = getLineForOffset(mark.start)
    val last = getLineForOffset(mark.endExclusive - 1)
    for (line in first..last) {
        val start = maxOf(mark.start, getLineStart(line))
        val end = minOf(mark.endExclusive, getLineEnd(line, visibleEnd = true))
        if (start >= end) continue
        var left = Float.POSITIVE_INFINITY
        var right = Float.NEGATIVE_INFINITY
        for (index in start until end) {
            if (layoutInput.text[index].isWhitespace()) continue
            val box = getBoundingBox(index)
            left = minOf(left, box.left)
            right = maxOf(right, box.right)
        }
        if (left >= right) continue
        val rtl = getParagraphDirection(start) == ResolvedTextDirection.Rtl
        val row = Rect(left - padding, getLineTop(line), right + padding, getLineBottom(line))
        path.addRoundRect(row.phraseRow(radius, line == first, line == last, rtl))
    }
    return path
}

internal fun Rect.phraseRow(
    radius: Float,
    first: Boolean,
    last: Boolean,
    rtl: Boolean,
): RoundRect {
    val curve = CornerRadius(radius)
    val start = if (first) curve else CornerRadius.Zero
    val end = if (last) curve else CornerRadius.Zero
    return if (rtl) RoundRect(this, end, start, start, end) else RoundRect(this, start, end, end, start)
}
