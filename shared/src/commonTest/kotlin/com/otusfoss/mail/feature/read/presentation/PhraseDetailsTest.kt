package com.otusfoss.mail.feature.read.presentation

import com.otusfoss.mail.feature.read.domain.byChunk
import com.otusfoss.mail.feature.read.domain.highlightBody
import com.otusfoss.mail.feature.read.domain.highlightPhrases
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class PhraseDetailsTest {
    private val action = "bring the two paper samples to Studio 3"
    private val date = "on Wednesday, 6 January?"
    private val time = "from 13:00 to 13:45."
    private val booking = "I've booked the room $time"

    @Test
    fun largerBudgetsReachOtherParagraphsBeforeAddingBookingDetails() =
        runTest {
            val second = "take a look from the tram stop"
            val deadline = "if we choose a colour by the end of the review."
            val text =
                "Hi Ruby,\n\nCan you $action $date $booking\n" +
                    "Could you $second and see which one you can read from there?\n" +
                    "The print shop can still fit us in on Friday $deadline\n" + "oak ".repeat(104)
            val first = "$action $date"
            val expected = listOf(listOf(first), listOf(first, deadline), listOf(first, time, second, deadline))
            val chunks = plainPage(text).chunks
            val body = assertNotNull(chunks.highlightBody())
            listOf(8, 15, 25).forEachIndexed { index, percent ->
                val selected = highlightPhrases(body, 150, percent)
                assertNotNull(body.byChunk(chunks, selected))
                assertEquals(expected[index], selected.map { body.text.substring(it.start, it.endExclusive) })
                assertTrue(highlightPhrases(body, 300, percent).isEmpty())
            }
        }

    @Test
    fun repeatedRequestsDoNotSpendTheBudgetTwice() =
        runTest {
            val request = "Please send the invoice by Friday."
            val body = assertNotNull(listOf("$request\n$request\n" + "oak ".repeat(150)).highlightBody())
            assertEquals(1, highlightPhrases(body, 0, 25).size)
        }

    @Test
    fun conditionsAndCorrectionsNeverLeaveAnIsolatedTime() =
        runTest {
            for (line in listOf("If you agree, $booking", "$booking Unless it rains.", "$booking Ignore that.")) {
                val body = assertNotNull(listOf("$line\n" + "oak ".repeat(160)).highlightBody())
                val selected = highlightPhrases(body, 0, 25)
                assertTrue(selected.none { body.text.substring(it.start, it.endExclusive) == time }, line)
            }
        }
}
