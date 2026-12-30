package com.otusfoss.mail.feature.read.presentation

import androidx.compose.ui.unit.IntSize
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** A file from mail asks for no more than a bitmap and a layout can take. */
class PageBoundsTest {
    @Test
    fun aBitmapKeepsItsShapeWithinTheLimits() {
        assertNull(IntSize(0, 10).boundedForBitmap())
        assertNull(IntSize(10, -1).boundedForBitmap())
        assertEquals(IntSize(1080, 1500), IntSize(1080, 1500).boundedForBitmap())
        assertEquals(IntSize(4096, 1), IntSize(1_000_000, 2).boundedForBitmap())
        val huge = checkNotNull(IntSize(Int.MAX_VALUE, Int.MAX_VALUE).boundedForBitmap())
        assertTrue(huge.width <= MAX_SIDE && huge.width.toLong() * huge.height <= MAX_PAGE_PIXELS)
    }

    @Test
    fun aPageRatioCanAlwaysBeLaidOut() {
        assertEquals(1f, pageRatio(Float.NaN))
        assertEquals(1f, pageRatio(0f))
        assertEquals(1f, pageRatio(Float.POSITIVE_INFINITY))
        assertEquals(100f, pageRatio(1e9f))
        assertEquals(0.5f, pageRatio(0.5f))
    }
}
