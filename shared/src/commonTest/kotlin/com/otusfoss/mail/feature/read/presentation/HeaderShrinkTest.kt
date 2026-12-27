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
        atEnd: Boolean = false,
    ) = header.follow(ScrollPoint(item, offset, atEnd))

    @Test
    fun itStaysFullUntilThePageHasLeftItsRoom() {
        listOf(0f, 50f, 100f).forEach(::scrollTo)
        assertFalse(header.small)
        scrollTo(120f)
        assertTrue(header.small)
        assertTrue(header.folded)
    }

    @Test
    fun aRestingFingerChangesNothing() {
        listOf(0f, 200f, 195f, 198f, 193f).forEach(::scrollTo)
        assertTrue(header.small)
    }

    @Test
    fun scrollingUpBringsItBackWithTheCard() {
        listOf(0f, 400f, 380f).forEach(::scrollTo)
        assertFalse(header.small)
        assertFalse(header.folded)
    }

    @Test
    fun theCardAlsoComesBackAtTheEndOfThePage() {
        listOf(0f, 400f).forEach(::scrollTo)
        scrollTo(900f, atEnd = true)
        assertTrue(header.small)
        assertFalse(header.folded)
        scrollTo(880f)
        scrollTo(895f)
        assertTrue(header.folded)
    }

    @Test
    fun aCardThatGrowsAtTheEndOfThePageStays() {
        listOf(0f, 400f).forEach(::scrollTo)
        scrollTo(900f, atEnd = true)
        // The page got longer under the card, and nobody scrolled.
        scrollTo(900f)
        assertFalse(header.folded)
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
        assertFalse(header.folded)
        scrollTo(400f)
        assertFalse(header.small)
    }
}
