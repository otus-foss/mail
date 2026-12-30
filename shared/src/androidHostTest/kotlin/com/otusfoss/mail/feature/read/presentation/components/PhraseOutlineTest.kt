package com.otusfoss.mail.feature.read.presentation.components

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Rect
import kotlin.test.Test
import kotlin.test.assertEquals

class PhraseOutlineTest {
    @Test
    fun onlyPhraseEndsAreRoundedInEitherDirection() {
        val row = Rect(0f, 0f, 100f, 24f)
        for (rtl in listOf(false, true)) {
            for (line in 0..2) {
                val shape = row.phraseRow(5f, first = line == 0, last = line == 2, rtl = rtl)
                val left = if (line == (if (rtl) 2 else 0)) CornerRadius(5f) else CornerRadius.Zero
                val right = if (line == (if (rtl) 0 else 2)) CornerRadius(5f) else CornerRadius.Zero
                assertEquals(left, shape.topLeftCornerRadius)
                assertEquals(left, shape.bottomLeftCornerRadius)
                assertEquals(right, shape.topRightCornerRadius)
                assertEquals(right, shape.bottomRightCornerRadius)
            }
        }
    }
}
