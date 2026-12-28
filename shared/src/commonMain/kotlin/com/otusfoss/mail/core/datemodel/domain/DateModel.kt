package com.otusfoss.mail.core.datemodel.domain

import com.otusfoss.mail.core.dates.domain.DateJudge
import com.otusfoss.mail.core.dates.domain.DateKind
import com.otusfoss.mail.core.dates.domain.Judgement

/**
 * A small language model that says what the days in a mail are for. It is trained to do only that,
 * runs on the device, and answers for the marks in a text, never with text of its own.
 * `../ml/models/date-detection` trains it and writes its file.
 */
internal class DateModel private constructor(
    override val version: Int,
    private val pieces: WordPieces,
    private val encoder: Encoder,
    private val verdict: LinearLayer,
    private val size: ModelSize,
    /** How sure the model has to be of a day for it to count. */
    private val sureEnough: Float,
) : DateJudge {
    /** A day that is for nothing the app shows gives null, as does every day of a text too long for the model. */
    override fun judge(text: String): List<Judgement?> {
        val split = pieces.split(text)
        if (split.days.isEmpty() || split.ids.size > size.places) return split.days.map { null }
        val rows = encoder.read(split.ids)
        val days = FloatArray(split.days.size * size.width)
        split.days.forEachIndexed { index, place ->
            rows.copyInto(days, index * size.width, place * size.width, (place + 1) * size.width)
        }
        val shares = verdict.of(days, split.days.size)
        return split.days.indices.map { shares.judgement(it * ANSWERS.size) }
    }

    private fun FloatArray.judgement(start: Int): Judgement? {
        toShares(start, ANSWERS.size)
        val best = ANSWERS.indices.maxBy { this[start + it] }
        val sureness = this[start + best]
        return ANSWERS[best]?.takeIf { sureness >= sureEnough }?.let { Judgement(it, sureness) }
    }

    companion object {
        /** The model in [file]; an exception when it is not a whole model of this format. */
        fun read(
            file: ByteArray,
            version: Int,
        ): DateModel {
            val bytes = ModelBytes(file)
            require(bytes.int() == MARK && bytes.int() == FORMAT) { "Not a date model" }
            val sureEnough = bytes.float()
            val count = bytes.int()
            val size = ModelSize(bytes.int(), bytes.int(), bytes.int(), bytes.int(), bytes.int())
            val scores = DoubleArray(count)
            val pieces =
                List(count) {
                    scores[it] = bytes.float().toDouble()
                    bytes.text()
                }
            val encoder = Encoder(bytes, count + WordPieces.FIRST_PIECE, size)
            val verdict = bytes.linear(size.width, ANSWERS.size)
            require(bytes.isRead) { "The model file goes on after its end" }
            return DateModel(version, WordPieces(pieces, scores), encoder, verdict, size, sureEnough)
        }

        /** What each answer stands for, in the order the model was trained with. */
        private val ANSWERS = listOf(null, DateKind.Due, DateKind.Event, DateKind.Renewal, DateKind.TrialEnd)

        /** "OTDM", the file's first four bytes. */
        private const val MARK = 0x4D44544F
        private const val FORMAT = 1
    }
}
