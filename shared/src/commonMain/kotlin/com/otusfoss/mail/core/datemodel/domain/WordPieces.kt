package com.otusfoss.mail.core.datemodel.domain

import com.otusfoss.mail.core.dates.domain.DAY_AHEAD
import com.otusfoss.mail.core.dates.domain.OTHER_DAY

/** A text as the model takes it: one [ids] entry per piece, and at which of them each day ahead stands. */
internal class PieceText(
    val ids: IntArray,
    val days: List<Int>,
)

/**
 * Splits text into the [pieces] the model knows, whole words or parts of them. Of all ways to split
 * a word, the one whose pieces have the highest total of [scores] wins. `../ml/models/date-detection` splits
 * the training texts the same way.
 */
internal class WordPieces(
    pieces: List<String>,
    private val scores: DoubleArray,
) {
    private val places = pieces.withIndex().associate { (place, piece) -> piece to place }
    private val longest = pieces.maxOf { it.length }
    private val unknown = scores.min() - UNKNOWN_COST

    fun split(text: String): PieceText {
        val ids = mutableListOf(START)
        val days = mutableListOf<Int>()
        var from = 0
        (text.indices.filter { text[it] == DAY_AHEAD || text[it] == OTHER_DAY } + text.length).forEach { mark ->
            addWords(text.substring(from, mark), ids)
            if (mark < text.length) {
                if (text[mark] == DAY_AHEAD) days += ids.size
                ids += if (text[mark] == DAY_AHEAD) DAY else OTHER
            }
            from = mark + 1
        }
        ids += END
        return PieceText(ids.toIntArray(), days)
    }

    private fun addWords(
        text: String,
        ids: MutableList<Int>,
    ) {
        val joined = text.withJoinedWords()
        val best = DoubleArray(joined.length + 1) { if (it == 0) 0.0 else Double.NEGATIVE_INFINITY }
        val starts = IntArray(joined.length + 1)
        val chosen = IntArray(joined.length + 1)

        fun offer(
            from: Int,
            until: Int,
            score: Double,
            id: Int,
        ) {
            if (best[from] + score <= best[until]) return
            best[until] = best[from] + score
            starts[until] = from
            chosen[until] = id
        }

        joined.indices.forEach { from ->
            for (until in from + 1..minOf(joined.length, from + longest)) {
                places[joined.substring(from, until)]?.let { offer(from, until, scores[it], it + FIRST_PIECE) }
            }
            val next = from + joined.lettersAt(from)
            if (joined.substring(from, next) !in places) offer(from, next, unknown, UNKNOWN)
        }
        val ends = generateSequence(joined.length) { starts[it] }.takeWhile { it > 0 }.toList()
        ids += ends.asReversed().map { chosen[it] }
    }

    /** The words of this text with the sign the pieces have for a space before each. */
    private fun String.withJoinedWords(): String =
        buildString {
            var starts = true
            this@withJoinedWords.forEach { letter ->
                if (!letter.isWhitespace()) {
                    if (starts) append(SPACE)
                    append(letter)
                }
                starts = letter.isWhitespace()
            }
        }

    /** An emoji takes two characters and counts as one letter. */
    private fun String.lettersAt(place: Int): Int =
        if (this[place].isHighSurrogate() && getOrNull(place + 1)?.isLowSurrogate() == true) 2 else 1

    companion object {
        private const val START = 0
        private const val END = 1
        private const val UNKNOWN = 2
        private const val DAY = 3
        private const val OTHER = 4

        /** The ids before the pieces' own. */
        const val FIRST_PIECE = 5
        private const val UNKNOWN_COST = 10.0
        private const val SPACE = '\u2581'
    }
}
