package com.otusfoss.mail.feature.read.presentation

import com.otusfoss.mail.feature.read.domain.HighlightRange
import com.otusfoss.mail.feature.read.domain.byChunk
import com.otusfoss.mail.feature.read.domain.highlightBody
import com.otusfoss.mail.feature.read.domain.highlightPhrases
import com.otusfoss.mail.feature.read.domain.overlaps
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class HighlightExclusionsTest {
    private val visible = "Please send the sketch by Monday."
    private val old = "Please confirm the transfer by Friday."
    private val filler = "The workshop has a wooden door. ".repeat(24)

    @Test
    fun foldedRepliesNeverReachTheSelectorAndMixedRepliesAbstain() =
        runTest {
            val page = plainPage("$visible\r\n$filler\r\n\r\n> $old")
            val body = assertNotNull(page.chunks.highlightBody())
            assertEquals("$visible\n${filler.trimEnd()}", body.text)
            assertEquals(1, page.quoteLevels.size)
            assertNull(plainPage("$visible\n> $old\n$filler").chunks.highlightBody())
        }

    @Test
    fun aGermanClosingProtectsTheCompanyNoticeAndQuotedReply() =
        runTest {
            val notice = "Diese Nachricht ist vertraulich. Bitte senden Sie die Unterlagen bis Freitag."
            val closing = "Mit freundlichen Grüßen\nRuby Stein\nStein Keramik GmbH\n$notice"
            val page = plainPage("$visible\n$filler\n$closing\n\n> $old")
            assertEquals(1, page.quoteLevels.size)
            val body = assertNotNull(page.chunks.highlightBody())
            val start = body.text.indexOf(closing)
            assertTrue(start > 0)
            assertEquals(listOf(HighlightRange(start, body.text.length)), body.excluded)
            val ranges = highlightPhrases(body, 150, 8)
            val mapped = assertNotNull(body.byChunk(page.chunks, ranges))
            assertEquals(listOf(HighlightRange(0, visible.length)), mapped.single())
            assertNull(body.byChunk(page.chunks, listOf(HighlightRange(body.text.indexOf("Bitte"), body.text.length))))
        }

    @Test
    fun signaturesAndFootersDoNotMeetTheMinimumOrAcceptAStaleRange() =
        runTest {
            val examples =
                listOf(
                    "-- \n$old",
                    "Best regards,\nRuby Stein\n$old",
                    "Sent from my phone\n$old",
                    "Confidentiality notice\n$old",
                    "Privacy policy. $old",
                    "Manage preferences. $old",
                )
            for (tail in examples) {
                val chunks = plainPage("$visible\n${"oak ".repeat(143)}\n$tail").chunks
                val input = assertNotNull(chunks.highlightBody())
                val stale = HighlightRange(input.text.indexOf(old), input.text.length)
                assertTrue(input.excluded.any(stale::overlaps), tail)
                assertNull(input.byChunk(chunks, listOf(stale)), tail)
                assertTrue(highlightPhrases(input, 150, 8).isEmpty(), tail)
                assertEquals(listOf(HighlightRange(0, visible.length)), highlightPhrases(input, 0, 8), tail)
            }
        }

    @Test
    fun addressesAndUrlsUseExactlyTheRangesOfLinkedText() =
        runTest {
            val chunks = plainPage("📬 ruby@example.org, then https://example.org/a.\n$visible").chunks
            val body = assertNotNull(chunks.highlightBody())
            val linked = body.links.map { body.text.substring(it.start, it.endExclusive) }
            assertEquals(listOf("ruby@example.org", "https://example.org/a"), linked)
            assertNull(body.byChunk(chunks, listOf(HighlightRange(3, body.text.indexOf('\n')))))
        }

    @Test
    fun thanksAtTheTopDoesNotEndTheMessage() =
        runTest {
            for (opening in listOf("Thanks!", "Many thanks,", "Hi Ruby,\n\nThanks!")) {
                val body = assertNotNull(plainPage("$opening\n$visible\n$filler").chunks.highlightBody(), opening)
                val start = body.text.indexOf(visible)
                assertEquals(
                    listOf(HighlightRange(start, start + visible.length)),
                    highlightPhrases(body, 0, 8),
                    opening,
                )
            }
        }

    @Test
    fun aMessageOfOnlyThanksAndANameStillEndsThere() =
        runTest {
            assertNull(plainPage("Thanks,\nRuby Stein\n$old").chunks.highlightBody())
        }
}
