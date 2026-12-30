package com.otusfoss.mail.core.messages.data

import com.otusfoss.mail.core.mail.EmailAddress
import com.otusfoss.mail.core.mail.EmailBodyPart
import com.otusfoss.mail.core.mail.EmailBodyValue
import com.otusfoss.mail.core.mail.EmailObject
import com.otusfoss.mail.core.mail.Keywords
import com.otusfoss.mail.core.messages.domain.MailLocation
import kotlinx.datetime.TimeZone
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ReactionsTest {
    private val grace = EmailAddress("Grace Hopper", "grace@example.org")
    private val ada = EmailAddress("Ada", "ada@example.org")
    private val view = ThreadView(shown = setOf("inbox"), trashAndJunk = emptySet(), own = setOf("ada@example.org"))
    private val rfcPart = EmailBodyPart(partId = "1", type = "text/plain", disposition = "Reaction")
    private val gmailPart = EmailBodyPart(partId = "2", type = "text/vnd.google.email-reaction+json")
    private val pdf = EmailBodyPart(partId = "3", name = "terms.pdf", type = "application/pdf")

    private fun rfcReaction(value: String) =
        EmailObject(
            id = "r1",
            receivedAt = "2026-10-02T09:30:00Z",
            inReplyTo = listOf("m1@example.org"),
            textBody = listOf(rfcPart),
            bodyValues = mapOf("1" to EmailBodyValue(value)),
        )

    private fun gmailReaction(json: String) =
        EmailObject(
            id = "r2",
            receivedAt = "2026-10-02T09:30:00Z",
            inReplyTo = listOf("m1@example.org"),
            hasAttachment = true,
            textBody = listOf(EmailBodyPart(partId = "1", type = "text/plain")),
            attachments = listOf(gmailPart),
            bodyValues = mapOf("2" to EmailBodyValue(json)),
        )

    @Test
    fun bothFormatsAreReactionsToTheirInReplyTo() {
        assertTrue(rfcReaction("👍").isReaction, "RFC 9078's disposition, in any case")
        assertTrue(gmailReaction("{}").isReaction, "Gmail's JSON part, beside its plain stand-in")
        assertEquals("m1@example.org", rfcReaction("👍").reactionTarget)
        val plain = EmailObject(id = "m1", receivedAt = "2026-10-01T09:30:00Z", textBody = listOf(EmailBodyPart("1")))
        assertFalse(plain.isReaction)
    }

    @Test
    fun aReactionPartBesideTextFilesOrNoTargetIsAMessage() {
        val withText = rfcReaction("👍").copy(textBody = listOf(rfcPart, EmailBodyPart("4", type = "text/plain")))
        assertFalse(withText.isReaction, "Hiding it would hide the text")
        assertFalse(rfcReaction("👍").copy(attachments = listOf(pdf)).isReaction, "Or the file")
        assertFalse(gmailReaction("{}").copy(attachments = listOf(gmailPart, pdf)).isReaction)
        assertFalse(rfcReaction("👍").copy(inReplyTo = null).isReaction, "It answers nothing")
        assertFalse(rfcReaction("👍").copy(inReplyTo = listOf("a@x", "b@x")).isReaction, "It answers one email")
        val html = rfcReaction("👍").copy(textBody = listOf(rfcPart.copy(type = "text/html")))
        assertFalse(html.isReaction, "RFC 9078's part is plain text")
    }

    @Test
    fun aGmailReactionIsNoFile() {
        val attributes =
            gmailReaction("{}").toMessage(MailLocation("Inbox", "Ada", "ada"), TimeZone.UTC).attributes
        assertFalse(attributes.hasAttachment, "No paperclip")
        assertEquals(emptyList(), attributes.attachments)
    }

    @Test
    fun emojiComeFromThePartValue() {
        assertEquals(listOf("👍"), rfcReaction(" 👍\r\n").reactionEmoji())
        assertEquals(listOf("❤️", "🇨🇭"), rfcReaction("❤️ 🇨🇭").reactionEmoji(), "Several emoji, flags too")
        assertEquals(listOf("👩🏽‍💻"), rfcReaction("👩🏽‍💻").reactionEmoji(), "Skin tones and joiners stay")
        assertEquals(listOf("‼️", "〰️"), rfcReaction("‼️ 〰️").reactionEmoji(), "Emoji among punctuation")
        assertEquals(emptyList(), rfcReaction("").reactionEmoji(), "An empty reaction takes the earlier one back")
        assertEquals(listOf("🎉"), gmailReaction("""{"emoji":"🎉","version":1}""").reactionEmoji())
    }

    @Test
    fun anythingButAFewEmojiStaysAMessage() {
        assertNull(rfcReaction("Buy now 👍").reactionEmoji(), "Text is no reaction")
        assertNull(rfcReaction("👍!").reactionEmoji())
        assertNull(rfcReaction("𝐒𝐞𝐧𝐝 𝐦𝐨𝐧𝐞𝐲").reactionEmoji(), "Styled letters outside the BMP")
        assertNull(rfcReaction("Ⓗⓔⓛⓛⓞ").reactionEmoji(), "Enclosed letters")
        assertNull(rfcReaction("“👍”").reactionEmoji(), "Quotes")
        assertNull(rfcReaction("👍👍👍👍").reactionEmoji(), "One token holds one emoji")
        assertNull(rfcReaction("👍 👍 👍 👍").reactionEmoji(), "Too many emoji")
        assertNull(gmailReaction("""{"emoji":"🎉","version":2}""").reactionEmoji(), "Only version 1 is known")
        assertNull(gmailReaction("not json").reactionEmoji())
        assertNull(rfcReaction("👍").copy(bodyValues = emptyMap()).reactionEmoji(), "No value was loaded")
        val cut = rfcReaction("👍").copy(bodyValues = mapOf("1" to EmailBodyValue("👍", isTruncated = true)))
        assertNull(cut.reactionEmoji())
    }

    @Test
    fun aRowLeavesReactionsOutOfItsCountDateAndSender() {
        val original =
            EmailObject(
                id = "m1",
                threadId = "t1",
                mailboxIds = mapOf("inbox" to true),
                keywords = mapOf(Keywords.SEEN to true),
                from = listOf(ada),
                to = listOf(grace),
                messageId = listOf("m1@example.org"),
                receivedAt = "2026-10-01T09:30:00Z",
            )
        val reaction =
            rfcReaction(
                "👍",
            ).copy(threadId = "t1", mailboxIds = mapOf("inbox" to true), from = listOf(grace))
        val row =
            reaction
                .toMessage(MailLocation("Inbox", "Ada", "ada", mailboxId = "inbox"), TimeZone.UTC)
                .inConversation(reaction, listOf(original, reaction), "inbox", view, TimeZone.UTC)
        val conversation = row.conversation!!
        assertEquals(1, conversation.messageCount)
        assertEquals(listOf("ada@example.org"), conversation.senders.map { it.address })
        assertEquals("ada@example.org", conversation.last.sender.address, "Ada's email names and dates the row")
        assertEquals("2026-10-01", conversation.last.received.date)
        assertTrue(conversation.awaitingReply, "Grace's 👍 is no reply")
        assertTrue(row.attributes.unread, "An unread reaction marks the row, so opening it reads the reaction too")
    }
}
