package com.otusfoss.mail.core.dates.data

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

private const val MOST = 128_000
private const val LINE = "Nothing to see in this line of a long mail.\n"

/** What is read of a mail stops at a length, at a line's end and between tags. */
class LongBodyTest {
    private val filler = LINE.repeat(MOST / LINE.length + 1)

    private fun texts(
        plain: String? = null,
        html: String? = null,
    ) = dateMail(plain = plain, html = html).writtenBody(forwarding = false).texts

    @Test
    fun eachPartIsCutAtALinesEnd() {
        val text = texts(plain = filler + filler).single()

        assertTrue(text.length <= MOST)
        assertTrue(text.endsWith("long mail."))
    }

    @Test
    fun aQuoteHeaderPastTheCutChangesNothing() {
        val quoted = "$filler\n-----Original Message-----\nFrom: a@example.org\nPlease pay."

        assertEquals(texts(plain = filler), texts(plain = quoted))
    }

    @Test
    fun aTagTheCutLeavesOpenIsNotText() {
        val open = "<p>Hello</p>".padEnd(200_000 - 10, ' ')
        val html = "$open<div data-note=\"never shown to anyone\">Bye</div>"

        assertFalse(texts(html = html).single().contains("data-note"))
    }
}
