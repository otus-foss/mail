package com.otusfoss.mail.core.datemodel.domain

import com.otusfoss.mail.core.datemodel.TINY_MODEL
import com.otusfoss.mail.core.dates.domain.DateKind
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class DateModelTest {
    private val model = DateModel.read(TINY_MODEL, version = 7)

    private fun kinds(
        text: String,
        model: DateModel = this.model,
    ) = model.judge(text).map { it?.kind }

    /** The file with the number that tells how sure the model has to be set to [sureness]. */
    private fun modelThatNeeds(sureness: Float): DateModel {
        val file = TINY_MODEL.copyOf()
        repeat(Float.SIZE_BYTES) { file[SURENESS_AT + it] = (sureness.toRawBits() shr (it * Byte.SIZE_BITS)).toByte() }
        return DateModel.read(file, version = 7)
    }

    @Test
    fun itAnswersAsPyTorchDoesWithTheSameWeights() {
        val answers =
            mapOf(
                "We meet on \uE000." to listOf(null),
                "we meet on \uE000." to listOf(DateKind.Event to 0.6228f),
                "please pay by \uE000" to listOf(null),
                "party on \uE000, not \uE001 \uE000" to listOf(DateKind.Event to 0.5632f, DateKind.Due to 0.5566f),
                "\uE000 \uD83C\uDF89 party  ü" to listOf(null),
            )
        answers.forEach { (text, expected) ->
            val judged = model.judge(text)
            assertEquals(expected.map { it?.first }, judged.map { it?.kind }, text)
            expected.zip(judged).forEach { (wanted, got) ->
                if (wanted != null && got != null) assertTrue(abs(wanted.second - got.sureness) < CLOSE, text)
            }
        }
    }

    @Test
    fun aDayItIsNotSureEnoughOfGivesNothing() {
        assertEquals(listOf(null), kinds("We meet on \uE000.", modelThatNeeds(0.5f)))
        assertEquals(listOf(DateKind.Event), kinds("We meet on \uE000.", modelThatNeeds(0.4f)))
        assertEquals(listOf(DateKind.Due), kinds("\uE000 \uD83C\uDF89 party  ü", modelThatNeeds(0.4f)))
    }

    @Test
    fun aTextWithNoDayAheadOrTooLongForItGivesNothing() {
        assertEquals(emptyList(), kinds("we meet on \uE001."))
        assertEquals(emptyList(), kinds(""))
        assertEquals(listOf(null, null), kinds("we meet on \uE000 ".repeat(2) + "y ".repeat(20)))
    }

    @Test
    fun aFileThatIsNoWholeModelIsRefused() {
        val wrong =
            mapOf(
                "empty" to byteArrayOf(),
                "a web page" to "<!DOCTYPE html><html><body>Not found</body></html>".encodeToByteArray(),
                "cut in its tables" to TINY_MODEL.copyOf(TINY_MODEL.size - 200),
                "cut at its end" to TINY_MODEL.copyOf(TINY_MODEL.size - 1),
                "too long" to TINY_MODEL + 0,
                "of a later format" to TINY_MODEL.copyOf().also { it[FORMAT_AT] = 2 },
            )
        wrong.forEach { (name, file) ->
            assertFailsWith<IllegalArgumentException>(name) { DateModel.read(file, version = 7) }
        }
    }

    private companion object {
        const val FORMAT_AT = 4
        const val SURENESS_AT = 8
        const val CLOSE = 0.0002f
    }
}
