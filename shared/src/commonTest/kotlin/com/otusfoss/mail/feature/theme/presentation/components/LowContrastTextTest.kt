package com.otusfoss.mail.feature.theme.presentation.components

import com.otusfoss.core.designsystem.theme.colors.ThemeColor
import com.otusfoss.mail.feature.theme.presentation.LowContrast
import kotlin.test.Test
import kotlin.test.assertEquals

class LowContrastTextTest {
    @Test
    fun aRatioJustBelowTheMinimumNeverReadsAsReachingIt() {
        val issue = LowContrast(ThemeColor.MutedText, ThemeColor.Page, ratio = 4.49f, required = 4.5f)
        assertEquals("Low contrast: Muted text on page. 4.4:1, needs 4.5:1", lowContrastText(issue, more = 0))
    }

    @Test
    fun theOtherPairsAreCountedAndWholeRatiosLoseTheirDecimal() {
        val issue = LowContrast(ThemeColor.AccentOutline, ThemeColor.Raised, ratio = 2f, required = 3f)
        assertEquals(
            "Low contrast: Accent outline on raised surfaces. 2:1, needs 3:1. 2 more",
            lowContrastText(issue, more = 2),
        )
    }
}
