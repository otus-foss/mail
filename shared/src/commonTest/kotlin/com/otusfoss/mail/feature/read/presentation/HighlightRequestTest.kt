package com.otusfoss.mail.feature.read.presentation

import com.otusfoss.mail.core.codes.domain.SignInCode
import com.otusfoss.mail.core.messages.domain.MailLocation
import com.otusfoss.mail.core.messages.domain.MailMessage
import com.otusfoss.mail.core.messages.domain.MailSender
import com.otusfoss.mail.core.messages.domain.MessageContent
import com.otusfoss.mail.core.messages.domain.MessageHtml
import com.otusfoss.mail.core.messages.domain.ReceivedAt
import com.otusfoss.mail.core.settings.domain.HighlightAmount
import com.otusfoss.mail.core.settings.domain.HighlightLength
import com.otusfoss.mail.core.settings.domain.PhraseHighlights
import com.otusfoss.mail.feature.read.domain.HIGHLIGHT_TEXT_LIMIT
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class HighlightRequestTest {
    private val page =
        MailMessage(
            "one",
            MailSender("Ruby Stein", "ruby@example.org"),
            "Paint samples",
            "",
            ReceivedAt("2026-12-05", "12:30"),
            MailLocation("Inbox", "studio"),
        )
    private val plain = MessageContent("Send the samples.", truncated = false, html = null)

    private fun request(
        message: MailMessage = page,
        content: MessageContent? = plain,
        choice: PhraseHighlights = PhraseHighlights(HighlightLength.All),
        preview: Boolean = false,
        hide: Boolean = false,
    ) = HighlightRequest.forPage(message, content, choice, preview, hide)

    @Test
    fun allFourThresholdsPassThroughAndOffMakesNoRequest() {
        assertNull(request(choice = PhraseHighlights.Off))
        val minimums = HighlightLength.entries.mapNotNull { request(choice = PhraseHighlights(it))?.minimumWords }
        assertEquals(listOf(0, 75, 150, 300), minimums)
        for (amount in HighlightAmount.entries) assertNull(request(choice = PhraseHighlights(amount = amount)))
        val caps =
            HighlightAmount.entries.map {
                request(
                    choice = PhraseHighlights(HighlightLength.All, it),
                )?.densityPercent
            }
        assertEquals(listOf(8, 15, 25), caps)
    }

    @Test
    fun previewsAndUnsupportedContentStayPlain() {
        assertNull(request(preview = true))
        assertNull(request(content = null))
        assertNull(request(content = plain.copy(text = " ")))
        assertNull(request(content = plain.copy(truncated = true)))
        assertNull(request(content = plain.copy(signInCode = SignInCode("123456"))))
        assertNotNull(request(content = plain.copy(html = MessageHtml("<p>Hi</p>", remoteContent = false))))
        assertNull(request(content = plain.copy(html = MessageHtml("<p>Hi</p>", false, truncated = true))))
        assertNotNull(request(content = plain.copy(text = "a".repeat(HIGHLIGHT_TEXT_LIMIT))))
        assertNull(request(content = plain.copy(text = "a".repeat(HIGHLIGHT_TEXT_LIMIT + 1))))
    }

    @Test
    fun theSameWordsNeverReuseAnAnswerAcrossOwnersOrChoices() {
        val current = assertNotNull(request())
        assertEquals(current, request())
        assertNotEquals(current, request(page.copy(location = page.location.copy(accountId = "home"))))
        assertNotEquals(current, request(page.copy(id = "two")))
        assertNotEquals(current, request(page.copy(emailId = "new")))
        assertNotEquals(current, request(content = plain.copy(text = "Keep the samples.")))
        assertNotEquals(current, request(choice = PhraseHighlights(HighlightLength.Long)))
        assertNotEquals(current, request(choice = PhraseHighlights(HighlightLength.All, HighlightAmount.More)))
        assertNotEquals(current, request(hide = true))
    }
}
