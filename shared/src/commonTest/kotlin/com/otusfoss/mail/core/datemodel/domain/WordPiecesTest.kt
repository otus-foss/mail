package com.otusfoss.mail.core.datemodel.domain

import com.otusfoss.mail.core.dates.domain.DAY_AHEAD
import com.otusfoss.mail.core.dates.domain.OTHER_DAY
import kotlin.test.Test
import kotlin.test.assertEquals

/** [WordPieces] with a few pieces, whose ids start at 5; `_` stands here for the sign before a word. */
class WordPiecesTest {
    private val pieces = listOf("_", "_pay", "_by", "_party", "_par", "ty", "p", "a", "y", ".")
    private val scores = doubleArrayOf(-3.0, -5.0, -4.0, -9.0, -5.0, -5.0, -4.0, -4.0, -4.0, -1.0)
    private val split = WordPieces(pieces.map { it.replace('_', '\u2581') }, scores)

    /** The pieces [text] is split into, with "?" for what no piece covers. */
    private fun read(text: String): String =
        split
            .split(text)
            .ids
            .joinToString(" ") { MARKS.getOrNull(it) ?: pieces[it - MARKS.size] }

    @Test
    fun theSplitWithTheHighestTotalWins() {
        assertEquals("< _pay _by >", read("pay by"))
        assertEquals("< _party >", read("party"), "one piece at -9 before two at -5 each")
        assertEquals("< _pay . >", read("pay."))
        assertEquals("< _by _pay a >", read("by paya"))
    }

    @Test
    fun spacesAndLineBreaksAreAllOneSpace() {
        assertEquals("< _pay _by >", read("  pay \n\t by\u00A0 "))
        assertEquals("< >", read(" \n "))
    }

    @Test
    fun aLetterWithoutAPieceIsUnknownAndAnEmojiIsOneLetter() {
        assertEquals("< _ ? _pay >", read("ü pay"))
        assertEquals("< _ ? ? >", read("\uD83C\uDF89\uD83C\uDF89"))
        assertEquals("< _ ? >", read("\uD83C"), "half an emoji, as a cut text can end")
    }

    @Test
    fun aMarkStandsAloneAndTellsItsPlace() {
        val text = split.split("pay by$DAY_AHEAD. $OTHER_DAY pay $DAY_AHEAD")

        assertEquals("< _pay _by @ _ . # _pay @ >", read("pay by$DAY_AHEAD. $OTHER_DAY pay $DAY_AHEAD"))
        assertEquals(listOf(3, 8), text.days)
    }

    private companion object {
        /** Start, end, unknown, a day ahead, and another day. */
        val MARKS = listOf("<", ">", "?", "@", "#")
    }
}
