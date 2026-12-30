package com.otusfoss.mail.feature.compose.domain

import com.otusfoss.mail.core.messages.domain.ComposeRequest
import com.otusfoss.mail.core.messages.domain.Draft
import com.otusfoss.mail.core.messages.domain.DraftAttachment
import com.otusfoss.mail.core.messages.domain.MailAttachment
import com.otusfoss.mail.core.messages.domain.MailSender
import com.otusfoss.mail.core.messages.domain.OriginalMessage
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** Which drafts promise a file, and the words Write quotes; the tests by language cover the wording. */
class AttachmentMentionTest {
    private fun mention(
        body: String,
        subject: String = "",
    ) = Draft("a1", subject = subject, body = body).missingAttachmentMention()

    @Test
    fun theMentionIsQuotedAsTheUserWroteIt() {
        assertEquals("anbei", mention("Hallo Ada,\n\nanbei die Rechnung."))
        assertEquals("Angehängt", mention("Hallo 👋\nAngehängt: das Protokoll"))
        assertEquals("I’ve attached", mention("Hi! I’ve attached the plan."))
        assertEquals("s. Anhang", mention("Details s. Anhang."))
        assertEquals("pièce jointe", mention("La pièce jointe contient le devis."))
    }

    @Test
    fun theFirstMentionCounts() {
        assertEquals("anbei", mention("Hi, anbei der Plan. The invoice is attached too."))
        assertEquals("see attached", mention("Please see attached. Anbei auch der Plan."))
    }

    @Test
    fun aDraftWithAFileMissesNothing() {
        val file = DraftAttachment("f1", "Plan.pdf", "application/pdf", 10)
        assertNull(Draft("a1", body = "See attached", attachments = listOf(file)).missingAttachmentMention())
        val image = file.copy(name = "Plan.png", type = "image/png", inline = true)
        assertNull(Draft("a1", body = "See attached", attachments = listOf(image)).missingAttachmentMention())
    }

    @Test
    fun aForwardWithFilesIsNotAskedAbout() {
        val original =
            OriginalMessage(
                "a1",
                "m1",
                "Plan",
                MailSender("Grace", "grace@example.org"),
                emptyList(),
                emptyList(),
                sentLabel = "2026-10-12 09:14",
                body = "Please find the plan attached.",
            )
        val files = listOf(MailAttachment("plan.pdf", "application/pdf", 10, "b1"))
        val forward = ComposeRequest.Forward(original, files).startDraft("a1", emptyList())
        assertNull(forward.copy(body = "See attached").missingAttachmentMention())
        assertEquals(
            "See attached",
            forward.copy(body = "See attached", attachments = emptyList()).missingAttachmentMention(),
        )
    }

    @Test
    fun onlyTheUsersOwnTextCounts() {
        val quote = "On Monday, Ada wrote:\n> I've attached the plan."
        assertNull(Draft("a1", body = "Thanks!", quote = quote).missingAttachmentMention())
        assertNull(mention("Thanks!\n\n$quote"), "A draft from another app keeps its quote in the body")
    }

    @Test
    fun aSubjectCountsUnlessItRepeatsTheOriginals() {
        assertEquals("attached", mention("Hi Ada", subject = "Invoice attached"))
        assertNull(mention("Hi Ada", subject = "Re: Invoice attached"))
        assertNull(mention("Hi Ada", subject = "Fwd: Rechnung anbei"))
    }

    @Test
    fun aLookalikeDoesNotHideAPromiseBesideIt() {
        assertEquals("I've attached", mention("Thanks for your attachment and I've attached mine"))
        assertEquals("anbei", mention("Danke für den Anhang, anbei meine Version."))
    }

    @Test
    fun anEmptyDraftPromisesNothing() = assertNull(mention(""))
}
