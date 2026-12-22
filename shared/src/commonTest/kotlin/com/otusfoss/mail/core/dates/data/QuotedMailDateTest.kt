package com.otusfoss.mail.core.dates.data

import com.otusfoss.mail.core.dates.domain.FoundDates
import kotlinx.datetime.TimeZone
import kotlin.test.Test
import kotlin.test.assertEquals

/** A date or a booking in quoted mail is not the sender's, however the quote is written. */
class QuotedMailDateTest {
    private val booking =
        """<div itemscope itemtype="https://schema.org/EventReservation"><div itemprop="reservationFor" itemscope>
        <meta itemprop="name" content="The Paper Lanterns"><meta itemprop="startDate" content="2027-03-12"></div></div>"""
    private val quoted = "<p>Due date: 29.01.2027</p>$booking"
    private val quotedPlain = "Due date: 29.01.2027"
    private val both = listOf("Due 2027-01-29", "Event 2027-03-12")

    private fun read(
        html: String? = null,
        plain: String? = null,
        subject: String = "Re: Your invoice",
        trackForwards: Boolean = false,
    ): List<String> =
        MailDateReader(zone = { TimeZone.of("Europe/Zurich") }, trackForwards = trackForwards)
            .read(dateMail(plain, html, subject))
            .kinds()

    private fun FoundDates.kinds() = dates.map { "${it.kind} ${it.day}" }

    private fun assertNothing(
        html: String,
        plain: String,
    ) {
        assertEquals(emptyList(), read(html = html), html)
        assertEquals(emptyList(), read(plain = plain), plain)
        assertEquals(emptyList(), read(html = html, plain = plain), html)
    }

    private fun fields(vararg lines: String) = lines.joinToString("<br>") { "<b>${it.replace(":", ":</b>")}" }

    @Test
    fun theSameWordsAndBookingCountWhenTheSenderWritesThem() {
        assertEquals(both, read(html = quoted))
        assertEquals(both, read(html = quoted, plain = quotedPlain))
    }

    @Test
    fun answersBetweenCiteBlocksAreReadWithoutTheBlocks() {
        val cite = """<blockquote type="cite">$quoted</blockquote>"""
        assertNothing("<p>Yes.</p>$cite<p>No.</p>$cite", "Yes.\n> $quotedPlain\nNo.\n> $quotedPlain")
        assertNothing(
            "$cite<p>One.</p>$cite<p>Two.</p>$cite",
            "> $quotedPlain\nOne.\n> $quotedPlain\nTwo.\n> $quotedPlain",
        )
    }

    @Test
    fun answersInsideAGmailQuoteWithNothingAboveGoWithIt() {
        assertNothing(
            """<div class="gmail_quote gmail_quote_container"><div class="gmail_attr">On Mon, 4 Jan 2027 wrote:</div>
            <blockquote class="gmail_quote">$quoted<p>Fine by me.</p></blockquote></div>""",
            "On Mon, 4 Jan 2027 at 10:00 Billing <billing@example.org> wrote:\n> $quotedPlain\nFine by me.",
        )
    }

    @Test
    fun aBlockquoteInTheMiddleIsNotTheSenders() {
        assertNothing("<p>Look:</p><blockquote>$quoted</blockquote><p>Thanks.</p>", "Look:\n> $quotedPlain\nThanks.")
    }

    @Test
    fun anOutlookReplyWithNothingAboveTheHeaderGivesNothing() {
        val header =
            fields("From: Billing", "Sent: Monday, 4 January 2027", "To: Alex", "Subject: Your invoice")
        assertNothing(
            """<div></div><hr><div id="divRplyFwdMsg">$header</div>$quoted""",
            "\n________________________________\nFrom: Billing\nSent: Monday\nTo: Alex\nSubject: Invoice\n\n$quotedPlain",
        )
    }

    @Test
    fun outlookHeadersInFrenchAndItalianEndTheMail() {
        val french =
            fields("De&nbsp;: Facturation", "Envoy&eacute;&nbsp;: lundi", "&Agrave;&nbsp;: Alex", "Objet&nbsp;: Devis")
        val italian = fields("Da: Fatture", "Inviato: lunedì", "A: Alex", "Oggetto: Preventivo")
        listOf(french, italian).forEach { header ->
            val bordered = """<div style="border:none;border-top:solid #E1E1E1 1.0pt"><p>$header</p></div>"""
            assertEquals(emptyList(), read(html = "<p>Merci.</p>$bordered$quoted"), header)
        }
        listOf(
            "Merci.\n\nDe\u00A0: Facturation\nEnvoyé\u00A0: lundi\nObjet\u00A0: Devis\n\n$quotedPlain",
            "Grazie.\n\nDa: Fatture\nInviato: lunedì\nA: Alex\nOggetto: Preventivo\n\n$quotedPlain",
        ).forEach { assertEquals(emptyList(), read(plain = it), it) }
    }

    @Test
    fun aYahooQuoteGoes() {
        assertNothing("""<p>Ok.</p><div class="yahoo_quoted" id="y1"><div>$quoted</div></div>""", "Ok.\n> $quotedPlain")
    }

    @Test
    fun plainFieldsWithoutASeparatorEndTheTextAndTheMarkupIsNotRead() {
        val plain = "Ok.\n\nFrom: Billing\nSent: Monday\nSubject: Invoice\n\n$quotedPlain"
        assertEquals(emptyList(), read(plain = plain))
        // The HTML shows no quote, yet the booking in it belongs to what the text quotes.
        assertEquals(emptyList(), read(html = "<p>Ok.</p>$booking", plain = plain))
        assertEquals(emptyList(), read(html = "<p>Ok.</p>$booking", plain = "Ok.\n> $quotedPlain"))
    }

    @Test
    fun aQuoteUnderAFrenchItalianOrBareLineIsNotRead() {
        listOf(
            "Le 19 janv. 2027 à 10:02, Billing a écrit :",
            "Il giorno mar 19 gen 2027 alle ore 10:02 Billing ha scritto:",
            "Il 19/01/2027 10:02, Billing ha scritto:",
            "-----Message d'origine-----",
            "-----Messaggio originale-----",
            "Karen Dill &lt;k@example.org&gt; wrote:",
        ).forEach {
            val written = it.replace("&lt;", "<").replace("&gt;", ">")
            assertNothing("<p>Ok.</p><div>$it</div>$quoted", "Ok.\n$written\n$quotedPlain")
        }
    }

    @Test
    fun anInvoiceThatOpensWithFromAndToIsRead() {
        val invoice = "From: Harbour Design\nTo: Robin\nSubject: Invoice 4411\nDue date: 29.01.2027"
        assertEquals(listOf("Due 2027-01-29"), read(plain = invoice, subject = "Invoice 4411"))
        val html = "<p>${invoice.replace("\n", "<br>")}</p>"
        assertEquals(listOf("Due 2027-01-29"), read(html = html, subject = "Invoice 4411"))
    }

    @Test
    fun aTicketsFromAndToAreNoQuoteHeader() {
        val route = "From: Zurich<br>To: Milan<br>Date: 12 March"
        assertEquals(listOf("Event 2027-03-12"), read(html = "<p>$route</p>$booking", subject = "Your ticket"))
    }

    @Test
    fun quoteTagsInCommentsAndScriptsCutNothing() {
        val hidden = """<!-- <blockquote> -->"""
        val html = hidden + """<script>var q = "<blockquote>";</script><a title="<blockquote>">x</a>$quoted"""
        assertEquals(both, read(html = html))
    }

    @Test
    fun aForwardThatCountsKeepsWhatItForwards() {
        val html = """<p>For you.</p><div class="gmail_quote">---------- Forwarded message ---------<br>$quoted</div>"""
        assertEquals(both, read(html = html, subject = "Fwd: Your invoice", trackForwards = true))
        assertEquals(emptyList(), read(html = html, subject = "Fwd: Your invoice"))
        // A reply to a forward quotes it like any other reply.
        assertEquals(emptyList(), read(html = html, subject = "Re: Fwd: Your invoice", trackForwards = true))
    }

    @Test
    fun aBillLaidOutInABlockquoteIsTheSendersOwn() {
        val bill = "<p>Hello Mira,</p><blockquote><p>Amount due: $49.00<br>$quoted</p></blockquote><p>Thank you.</p>"
        assertEquals(both, read(html = bill, subject = "Invoice 1021"))
        assertEquals(emptyList(), read(html = bill, subject = "Re: Invoice 1021"))
        val announced = "<p>On Monday Tom wrote:</p><blockquote>$quoted</blockquote>"
        assertEquals(emptyList(), read(html = announced, subject = "Invoice 1021"))
    }
}
