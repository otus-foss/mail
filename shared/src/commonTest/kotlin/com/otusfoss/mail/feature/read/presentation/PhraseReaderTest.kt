package com.otusfoss.mail.feature.read.presentation

import com.otusfoss.mail.feature.read.domain.GAP_NOTE
import com.otusfoss.mail.feature.read.domain.HighlightRange
import com.otusfoss.mail.feature.read.domain.byChunk
import com.otusfoss.mail.feature.read.domain.highlightBody
import com.otusfoss.mail.feature.read.domain.highlightPhrases
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class PhraseReaderTest {
    private val phrase = "Please send the invoice by Friday."
    private val first = "📬 $phrase"
    private val body = first + "\n" + "The studio has a new desk. ".repeat(24)

    @Test
    fun moreKeepsThePhrasesAlreadySelected() =
        runTest {
            val text =
                "Please send the invoice by Friday.\nPlease confirm the order by Monday.\n" +
                    "Please bring the samples by Tuesday.\n" + "The studio has a new desk. ".repeat(11)
            val expected = listOf(HighlightRange(0, 34), HighlightRange(35, 70), HighlightRange(71, 107))
            val input = assertNotNull(plainPage(text).chunks.highlightBody())
            listOf(8, 15, 25).forEachIndexed { index, percent ->
                assertEquals(expected.take(index + 1), highlightPhrases(input, 75, percent))
                assertTrue(highlightPhrases(input, 300, percent).isEmpty())
            }
        }

    @Test
    fun aCompletePhraseKeepsItsUtf16OffsetsAcrossTheRealSelector() =
        runTest {
            val chunks = plainPage("$body\n\n> $phrase").chunks
            val input = assertNotNull(chunks.highlightBody())
            val ranges = highlightPhrases(input, 150, 8)
            assertEquals(listOf(HighlightRange(3, 37)), ranges)
            assertEquals(listOf(ranges), input.byChunk(chunks, ranges))
            assertEquals(phrase, chunks.single().substring(3, 37))
        }

    @Test
    fun onlyNewWordsCountAtEachInclusiveThreshold() =
        runTest {
            for (threshold in listOf(75, 150, 300)) {
                for (delta in -1..1) {
                    val text = "$first\n" + "oak ".repeat(threshold - 6 + delta) + "\n-- \n" + "pine ".repeat(25)
                    val input = assertNotNull(plainPage(text).chunks.highlightBody())
                    val result = highlightPhrases(input, threshold, 8)
                    assertEquals(delta >= 0, result.isNotEmpty(), "$threshold with delta $delta")
                }
            }
        }

    @Test
    fun repeatTextAndAnEmptyChunkKeepTheirOwnOffsets() =
        runTest {
            val chunks = listOf(first, "", first)
            val input = assertNotNull(chunks.highlightBody())
            val selected = HighlightRange(3, 37)
            val placed = input.byChunk(chunks, listOf(selected, HighlightRange(42, 76)))
            assertEquals(listOf(listOf(selected), emptyList(), listOf(selected)), placed)
            assertNull(input.byChunk(chunks, listOf(HighlightRange(3, 76))))
        }

    @Test
    fun anyInvalidSpanRejectsTheWholeAnswer() =
        runTest {
            val chunks = listOf("📬 cafe\u0301 now. https://example.org", "Post it.")
            val input = assertNotNull(chunks.highlightBody())
            val link = input.links.single()
            assertEquals("https://example.org", input.text.substring(link.start, link.endExclusive))
            val good = HighlightRange(3, 8)
            val end = input.text.length
            val last = HighlightRange(end - 8, end)
            assertNotNull(input.byChunk(chunks, listOf(good, last)))
            val bad =
                listOf(
                    listOf(HighlightRange(-1, 8)),
                    listOf(HighlightRange(0, 1)),
                    listOf(HighlightRange(3, 7)),
                    listOf(HighlightRange(7, 8)),
                    listOf(HighlightRange(3, 3)),
                    listOf(HighlightRange(8, 3)),
                    listOf(HighlightRange(3, Int.MAX_VALUE)),
                    listOf(last, good),
                    listOf(good, good),
                    listOf(good, link),
                    listOf(HighlightRange(3, end)),
                )
            bad.forEach { assertNull(input.byChunk(chunks, it), it.toString()) }
        }

    @Test
    fun theSamePhraseSurvivesRealChunkAndLineEndingChanges() =
        runTest {
            val repeated = "The studio has a new desk. ".repeat(142)
            val page = plainPage("$repeated\r\n$first\r\n$repeated\r\n> $phrase")
            val input = assertNotNull(page.chunks.highlightBody())
            val ranges = highlightPhrases(input, 300, 8)
            assertTrue(page.chunks.size >= 2)
            val marks = assertNotNull(input.byChunk(page.chunks, ranges))
            val selected =
                page.chunks.zip(marks).flatMap { (chunk, spans) ->
                    spans.map { chunk.substring(it.start, it.endExclusive) }
                }
            assertEquals(listOf(phrase), selected)
            assertEquals(1, page.quoteLevels.size)
        }

    @Test
    fun shortMessagesMayAbstainEvenWithNoMinimum() =
        runTest {
            assertNull(plainPage("").chunks.highlightBody())
            assertNull(plainPage("> $phrase").chunks.highlightBody())
            for (text in listOf("Hi", "x\uD800", "a\uDC00")) {
                val input = assertNotNull(plainPage(text).chunks.highlightBody())
                assertTrue(highlightPhrases(input, 0, 8).isEmpty())
            }
        }

    @Test
    fun aGapNeverReachesTheSelector() =
        runTest {
            val reader = PhraseReader { _, _, _ -> throw AssertionError("Unexpected work") }
            assertNull(withContext(Dispatchers.Default) { reader.read(listOf("Hi\n$GAP_NOTE\nBye"), 0, 8) })
        }

    @Test
    fun aFailedSelectorLeavesTheOriginalTextAndLinks() =
        runTest {
            val chunks = listOf("Apply here. www.example.org")
            val reader = PhraseReader { _, _, _ -> error("Unavailable") }
            assertNull(withContext(Dispatchers.Default) { reader.read(chunks, 0, 8) })
            assertTrue(assertNotNull(chunks.highlightBody()).links.isNotEmpty())
        }

    @Test
    fun aGreetingOnItsOwnLineDoesNotHideTheRequestAfterIt() =
        runTest {
            val greetings =
                listOf(
                    "Good morning,",
                    "Hey Ruby,",
                    "Sehr geehrte Frau Stein,",
                    "Hi Dr. Stein,",
                    "Chère Nora,",
                    "Ruby,",
                )
            for (greeting in greetings) assertEquals(phrase, onlyPhrase("$greeting\n$phrase"), greeting)
        }

    @Test
    fun aConditionCutByALineBreakStillHidesTheRequest() =
        runTest {
            for (start in listOf("If you are free,", "Before Friday,")) assertNull(onlyPhrase("$start\n$phrase"), start)
        }

    @Test
    fun anOfferToHelpDoesNotWithdrawTheRequestBeforeIt() =
        runTest {
            val offers =
                listOf(
                    "If you have any questions, call me.",
                    "Wenn Sie Fragen haben, rufen Sie mich an.",
                    "Se hai dubbi, scrivimi.",
                )
            for (offer in offers) assertEquals(phrase, onlyPhrase("$phrase $offer"), offer)
            assertNotEquals(phrase, onlyPhrase("$phrase If the order was cancelled, wait for me."))
        }

    /** The one phrase highlighted in [opening], which a long plain text follows. */
    private suspend fun onlyPhrase(opening: String): String? {
        val input =
            assertNotNull(plainPage("$opening\n" + "The studio has a new desk. ".repeat(24)).chunks.highlightBody())
        return highlightPhrases(input, 0, 8).singleOrNull()?.let { input.text.substring(it.start, it.endExclusive) }
    }
}
