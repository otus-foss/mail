package com.otusfoss.mail.feature.read.presentation.components

import com.otusfoss.mail.core.mail.EmailBodyPart
import com.otusfoss.mail.core.mail.EmailBodyValue
import com.otusfoss.mail.core.mail.EmailObject
import com.otusfoss.mail.core.messages.data.toMessageHtml
import com.otusfoss.mail.feature.read.presentation.HighlightRequest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class HtmlHighlightsTest {
    private val filler = "<p>" + "The gallery has a wooden floor. ".repeat(26) + "</p>"
    private val action = "Please send the invoice by Friday."
    private val opening = Regex("""<span style="[^"]+">""")

    private suspend fun mark(
        html: String,
        minimum: Int = 150,
    ): String {
        val message =
            EmailObject(
                id = "studio",
                receivedAt = "2026-12-30T12:00:00Z",
                htmlBody = listOf(EmailBodyPart("part", type = "text/html")),
                bodyValues = mapOf("part" to EmailBodyValue(html)),
            )
        val body = assertNotNull(message.toMessageHtml())
        val request = HighlightRequest("home", "studio", "mail", html, true, minimum, 25)
        return withContext(Dispatchers.Default) { body.html.markPhrases(assertNotNull(body.reader), request) }
    }

    @Test
    fun inlineFormattingAndEncodedCharactersKeepTheirSource() =
        runTest {
            val text = "<p>Please send <b>the&nbsp;invoice</b> by Friday&#46;</p>"
            val result = mark(text + filler)
            assertTrue("the&nbsp;invoice</span>" in result)
            assertTrue("box-decoration-break:slice" in result)
            assertEquals(1, Regex("border-start-start-radius").findAll(result).count())
            assertEquals(1, Regex("border-end-end-radius").findAll(result).count())
            assertTrue("Friday&#46;</span>" in result)
            assertEquals(text + filler, result.replace(opening, "").replace("</span>", ""))
        }

    @Test
    fun protectedAndInvisibleWordsStayUntouched() =
        runTest {
            val html =
                "<style>p {color:black}</style><!-- $action --><p hidden>$action</p>" +
                    "<a href='https://example.org'><b>$action</b></a><blockquote>$action</blockquote>" +
                    "<p>Please <a href='mailto:person@example.org'>send</a> the invoice by Friday.</p>"
            assertEquals(html + filler, mark(html + filler))
            val short = "<div style='display:none'>$filler</div><p>$action</p>"
            assertEquals(short, mark(short))
        }

    @Test
    fun laterWithdrawalStillCancelsFormattedRequest() =
        runTest {
            val html = "<div>$action</div><p>Ignore <em>that</em> request.</p>$filler"
            assertEquals(html, mark(html))
        }
}
