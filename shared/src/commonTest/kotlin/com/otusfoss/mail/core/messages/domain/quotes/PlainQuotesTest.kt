package com.otusfoss.mail.core.messages.domain.quotes

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class PlainQuotesTest {
    @Test
    fun aLongRunOfOriginalMessageLinesDoesNotOverflowTheStack() {
        val text = "Hi\n" + "-----Original Message-----\n".repeat(50_000) + "Earlier text"
        assertEquals("Hi", splitPlainQuote(text)?.body)
    }

    @Test
    fun aSecondOriginalMessageLineStillLeavesTheSenderNamed() {
        val text =
            "$reply\n\n-----Original Message-----\n\n-----Original Message-----\n" +
                "From: Margaret Knuth <m@x.example>\nSent: Thursday, October 10, 2026 9:14 AM\n\nI went through the plan."
        assertEquals(
            PlainQuote(reply, margaret("10 Oct 2026, 9:14 AM"), "I went through the plan."),
            splitPlainQuote(text),
        )
    }

    /** Margaret's header, whose pill shows [fullDate], as the quote's own line writes it. */
    private fun margaret(fullDate: String = "10 Oct") = QuoteHeader("Margaret Knuth", "m@x.example", "10 Oct", fullDate)

    private val reply = "Sounds good, Thursday 10 it is.\n\nKatherine"
    private val quoted = "> I went through the plan with legal.\n>\n> > Earlier text"

    @Test
    fun splitsAtAppleMailHeader() {
        val text = "$reply\n\nOn 10 Oct 2026, at 09:14, Margaret Knuth <m@x.example> wrote:\n\n$quoted"
        assertEquals(
            PlainQuote(reply, margaret("10 Oct 2026, 09:14"), "I went through the plan with legal.\n\n> Earlier text"),
            splitPlainQuote(text),
        )
    }

    @Test
    fun splitsAtGmailHeader() {
        val text = "$reply\n\nOn Thu, Oct 10, 2026 at 9:14 AM Margaret Knuth <m@x.example> wrote:\n$quoted"
        assertEquals(margaret("10 Oct 2026, 9:14 AM"), splitPlainQuote(text)?.header)
        assertEquals(reply, splitPlainQuote(text)?.body)
    }

    @Test
    fun readsAHeaderWrappedOverTwoLines() {
        val text = "$reply\n\nOn Thu, Oct 10, 2026 at 9:14 AM Margaret Knuth\n<m@x.example> wrote:\n$quoted"
        assertEquals(margaret("10 Oct 2026, 9:14 AM"), splitPlainQuote(text)?.header)
    }

    @Test
    fun readsAHeaderWithoutAddress() {
        val text = "$reply\n\nOn 10 Oct 2026, Margaret Knuth wrote:\n$quoted"
        assertEquals(QuoteHeader("Margaret Knuth", null, "10 Oct", "10 Oct 2026"), splitPlainQuote(text)?.header)
    }

    @Test
    fun readsAGermanHeader() {
        val text = "$reply\n\nAm 10.10.2026 um 09:14 schrieb Margaret Knuth <m@x.example>:\n$quoted"
        assertEquals(margaret("10 Oct 2026"), splitPlainQuote(text)?.header)
    }

    @Test
    fun keepsADateItCannotRead() {
        val text = "$reply\n\nOn Thursday, Margaret Knuth wrote:\n$quoted"
        assertEquals(QuoteHeader("Margaret Knuth", null, "Thursday"), splitPlainQuote(text)?.header)
    }

    @Test
    fun splitsMarkedLinesThatRunToTheEnd() {
        val split = splitPlainQuote("$reply\n\n$quoted\n")
        assertEquals(PlainQuote(reply, null, "I went through the plan with legal.\n\n> Earlier text"), split)
    }

    @Test
    fun keepsRepliesWrittenBetweenQuotedLines() = assertNull(splitPlainQuote("> Can you?\nYes.\n> And Friday?\nNo."))

    @Test
    fun keepsAnswersWrittenBetweenQuotedLinesUnderAHeader() =
        listOf(
            "On 10 Oct 2026, Margaret Knuth wrote:",
            "Il 10 ottobre 2026, Margaret Knuth ha scritto:",
            "Margaret Knuth <m@x.example> wrote:",
            "Margaret Knuth\n<m@x.example> wrote:",
        ).forEach { assertNull(splitPlainQuote("Hi,\n\n$it\n> Ship now?\nNo.\n> Reorder?\nYes."), it) }

    @Test
    fun aListFooterOrSignatureUnderTheQuoteStillFolds() =
        listOf("_______________________________________________\nPlans mailing list", "-- \nKatherine")
            .forEach {
                val text = "$reply\n\nOn 10 Oct 2026, Margaret Knuth wrote:\n$quoted\n\n$it"
                assertEquals(reply, splitPlainQuote(text)?.body, it)
            }

    @Test
    fun aSentenceThatReadsLikeAHeaderHidesNothingUnderIt() =
        listOf(
            "On the order form I wrote:",
            "Am Empfang schrieb ich:",
            "Le client 4411 a écrit :",
            "Il cliente 4411 ha scritto:",
        ).forEach {
            val text = "Hello,\n\n$it\nUse the rear entrance.\n\nPlease use the front."
            assertNull(splitPlainQuote(text), it)
            assertEquals(text, ownText(text).text, it)
        }

    @Test
    fun theLastSentenceOfAReplyIsNotPartOfTheQuotedName() {
        val written = "Hi Karen,\nFriday works for me."
        val text = "$written\nKaren Dill <k@example.org> wrote:\n> Friday?"
        assertEquals(written, splitPlainQuote(text)?.body)
        assertEquals("Karen Dill", splitPlainQuote(text)?.header?.name)
        assertEquals(written, ownText(text).text)
    }

    @Test
    fun splitsAtOutlookOriginalMessage() {
        val text =
            "$reply\n\n-----Original Message-----\nFrom: Margaret Knuth <m@x.example>\n" +
                "Sent: Thursday, October 10, 2026 9:14 AM\nTo: Katherine\nSubject: Q4\n\nI went through the plan."
        assertEquals(
            PlainQuote(reply, margaret("10 Oct 2026, 9:14 AM"), "I went through the plan."),
            splitPlainQuote(text),
        )
    }

    @Test
    fun returnsNullWithoutAQuote() = assertNull(splitPlainQuote(reply))

    @Test
    fun returnsNullWhenOnlyAQuoteIsLeft() = assertNull(splitPlainQuote("On 10 Oct 2026, Ada wrote:\n> Hi"))
}
