package com.otusfoss.mail.feature.read.presentation

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** The header needs 100 pixels, and a move counts after 10. */
class HeaderShrinkTest {
    private val header = HeaderShrink(room = 100f, slop = 10f)

    private fun scrollTo(
        offset: Float,
        item: Int = 0,
    ) = header.follow(ScrollPoint(item, offset))

    @Test
    fun itStaysFullUntilThePageHasLeftItsRoom() {
        listOf(0f, 50f, 100f).forEach(::scrollTo)
        assertFalse(header.small)
        scrollTo(120f)
        assertTrue(header.small)
        assertFalse(header.returned)
    }

    @Test
    fun aRestingFingerChangesNothing() {
        listOf(0f, 200f, 195f, 198f, 193f).forEach(::scrollTo)
        assertTrue(header.small)
    }

    @Test
    fun scrollingUpBringsItBackWithTheHistoryUntilThePageIsAtItsTop() {
        listOf(0f, 400f, 380f).forEach(::scrollTo)
        assertFalse(header.small)
        assertTrue(header.returned)
        scrollTo(0f)
        assertFalse(header.returned)
    }

    @Test
    fun aListOfTextCountsAcrossItsParagraphs() {
        scrollTo(0f)
        scrollTo(30f, item = 2)
        assertTrue(header.small)
        scrollTo(25f, item = 2)
        assertTrue(header.small)
        scrollTo(200f, item = 1)
        assertFalse(header.small)
    }

    @Test
    fun anotherPageStartsWithTheFullHeader() {
        listOf(0f, 400f).forEach(::scrollTo)
        header.reset()
        assertFalse(header.small)
        scrollTo(400f)
        assertFalse(header.small)
    }
}
