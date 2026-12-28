package com.otusfoss.mail.feature.inbox.data

import com.otusfoss.mail.core.mail.EmailAddress
import com.otusfoss.mail.core.mail.EmailBodyPart
import com.otusfoss.mail.core.mail.EmailBodyValue
import com.otusfoss.mail.core.mail.EmailObject
import com.otusfoss.mail.core.messages.data.receivedAt
import com.otusfoss.mail.core.messages.domain.MessageContent
import com.otusfoss.mail.feature.read.data.toMessageContent
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class EmailBodyTest {
    private fun message(vararg parts: Pair<String?, EmailBodyValue>): MessageContent =
        EmailObject(
            id = "e1",
            receivedAt = "2026-10-01T12:00:00Z",
            textBody = parts.mapIndexed { index, (type, _) -> EmailBodyPart("$index", type = type) },
            bodyValues = parts.mapIndexed { index, (_, value) -> "$index" to value }.toMap(),
        ).toMessageContent()

    @Test
    fun aCodeTheReaderDoesNotSeeAsTheSendersOwnIsNotOffered() {
        val code = "Your code is 482913"

        fun offered(
            type: String,
            text: String,
        ) = message(type to EmailBodyValue(text)).signInCode?.value

        assertEquals("482913", offered("text/plain", code))
        assertNull(offered("text/plain", "See below.\n\n> $code"))
        assertNull(offered("text/html", "<p>Hello</p><div style=\"opacity: 0\">$code</div>"))
    }

    @Test
    fun aCodeIsReadOnlyFromWhatThePageShows() {
        val code = "Your verification code is 482913."

        fun offered(html: String) = alternatives(plain = code, html = html).signInCode?.value
        listOf(
            "<style>.x{display:none}</style><div class=\"x\">$code</div>",
            "<div style=\"height:0;overflow:hidden\">$code</div>",
            "<div style=\"position:absolute;left:-9999px\">$code</div>",
            "<div style=\"color:#FFFFFF\">$code</div>",
            "<p>Our autumn offers</p>",
        ).forEach { assertNull(offered("<p>Hello</p>$it"), it) }
        // A real sign-in mail, with its preview line hidden and its code on a colored box.
        val real =
            """<html><head><style>.pre{display:none;max-height:0;overflow:hidden}.box{background:#123456}</style></head>
            <body bgcolor="#f4f4f4"><div class="pre">Use this to sign in</div><table><tr><td class="box">
            <p style="color:#ffffff">Your verification code is</p><p style="color:#ffffff;font-size:32px">482913</p>
            </td></tr></table></body></html>"""
        assertEquals("482913", offered(real))
    }

    @Test
    fun aReplyQuotesTheTextThatThePageShows() {
        val html =
            """<style>.x{display:none}</style><p>Shall we meet <a href="https://e.example">here</a>?</p>
            <ul><li>Monday</li><li>Friday</li></ul><div class="x">Sheet</div><div style="opacity:0">Clear</div>
            <p style="color:#fff">White</p><blockquote>On Monday you wrote:<blockquote>Hi</blockquote></blockquote>"""
        val content = alternatives(plain = "Plain words that the page never shows.", html = html)
        assertEquals("Shall we meet here?\n\nMonday\nFriday\n\n> On Monday you wrote:\n\n>> Hi", content.text)
        // A page of pictures alone leaves nothing to quote, not the plain text beside it.
        assertEquals("", alternatives(plain = "Unseen.", html = "<img src=\"a.png\">").text)
    }

    @Test
    fun onlyHtmlPartsLoseTheirMarkup() {
        // A mixed message: an HTML part, then a plain footer whose text looks like markup.
        val body =
            message(
                "text/html" to EmailBodyValue("<p>Agenda &amp; notes</p>"),
                "text/plain" to EmailBodyValue("Answer <yes> or <no> &amp; sign."),
                null to EmailBodyValue("<b>untyped</b>"),
                "TEXT/HTML" to EmailBodyValue("<i>Thanks</i>"),
            ).text
        assertEquals("Agenda & notes\nAnswer <yes> or <no> &amp; sign.\n<b>untyped</b>\nThanks", body)
    }

    @Test
    fun hiddenCharactersInReferencesAreRemovedToo() {
        assertEquals("PayPal", message("text/html" to EmailBodyValue("<p>Pay&#x202E;Pal&#8206;</p>")).text)
    }

    @Test
    fun theDeliveryAddressStaysWithoutAWayToUnsubscribe() {
        val email =
            EmailObject(
                id = "e1",
                receivedAt = "2026-10-01T12:00:00Z",
                deliveredTo = listOf(listOf(EmailAddress(email = "alias@otus.example"))),
            )
        assertEquals(listOf("alias@otus.example"), email.toMessageContent().deliveredTo)
    }

    /** A message with a [plain] and an [html] version of its body. */
    private fun alternatives(
        plain: String,
        html: String,
    ): MessageContent =
        EmailObject(
            id = "e1",
            receivedAt = "2026-10-01T12:00:00Z",
            textBody = listOf(EmailBodyPart("t", type = "text/plain")),
            htmlBody = listOf(EmailBodyPart("h", type = "text/html")),
            bodyValues = mapOf("t" to EmailBodyValue(plain), "h" to EmailBodyValue(html)),
        ).toMessageContent()

    @Test
    fun aBlankAlternativeGivesWayToTheOtherOne() {
        assertEquals("See you at nine", alternatives("\n", "<p>See you at nine</p>").text)
        assertNull(alternatives("See you at nine", "<p> </p>").html)
        assertNotNull(alternatives("See you at nine", "<img src=\"cid:flyer\">").html)
    }

    @Test
    fun aCutOffBodyIsMarkedEvenWhenNoTextArrived() {
        val cut = EmailBodyValue("<html><head><style>body { margin: 0", isTruncated = true)
        val message = message("text/html" to cut)
        assertEquals("", message.text)
        assertTrue(message.truncated)
        assertFalse(message("text/plain" to EmailBodyValue("All of it")).truncated)
    }

    @Test
    fun aPartCutOffBeforeMoreTextIsMarkedWhereItStops() {
        val gap = "[Part of the message is missing here.]"
        val cut = EmailBodyValue("Minutes: we agre", isTruncated = true)
        val middle = message("text/plain" to cut, "text/plain" to EmailBodyValue("Ada"))
        assertEquals("Minutes: we agre\n$gap\nAda", middle.text)
        assertFalse(middle.truncated, "The end is all there, so nothing says it is missing")
        val both = message("text/plain" to cut, "text/plain" to EmailBodyValue("Ad", isTruncated = true))
        assertEquals("Minutes: we agre\n$gap\nAd", both.text)
        assertTrue(both.truncated)
        val last = message("text/plain" to cut, "text/html" to EmailBodyValue("<br>"))
        assertFalse(gap in last.text, "No text follows, so the cut is the end")
        assertTrue(last.truncated)
    }
}
