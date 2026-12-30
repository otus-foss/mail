package com.otusfoss.mail.feature.read.data

import com.otusfoss.mail.core.mail.EmailAddress
import com.otusfoss.mail.core.mail.EmailBodyPart
import com.otusfoss.mail.core.mail.EmailBodyValue
import com.otusfoss.mail.core.mail.EmailObject
import kotlin.test.Test
import kotlin.test.assertEquals

class ThreadReactionsTest {
    private val grace = EmailAddress("Grace Hopper", "grace@example.org")
    private val radia = EmailAddress("Radia", "radia@example.org")

    private val original =
        EmailObject(id = "m1", messageId = listOf("m1@example.org"), receivedAt = "2026-10-01T09:30:00Z")

    private fun reaction(
        id: String,
        from: EmailAddress?,
        emoji: String,
        day: Int,
        target: String = "m1@example.org",
    ) = EmailObject(
        id = id,
        mailboxIds = mapOf("inbox" to true),
        from = listOfNotNull(from),
        inReplyTo = listOf(target),
        receivedAt = "2026-10-0${day}T09:30:00Z",
        textBody = listOf(EmailBodyPart(partId = "1", type = "text/plain", disposition = "reaction")),
        bodyValues = mapOf("1" to EmailBodyValue(emoji)),
    )

    @Test
    fun reactionsFoldIntoTheEmailTheyAnswer() {
        val folded =
            listOf(original, reaction("r1", grace, "👍", day = 2), reaction("r2", radia, "👍 🎉", day = 3))
                .foldReactions("ada")
        assertEquals(listOf("m1"), folded.shown.map { it.id })
        val reactions = folded.byEmail.getValue("m1")
        assertEquals(listOf("👍", "🎉"), reactions.map { it.emoji })
        assertEquals(listOf("Grace Hopper", "Radia"), reactions[0].people.map { it.name })
        assertEquals(mapOf("r1" to setOf("inbox"), "r2" to setOf("inbox")), folded.mailboxes.getValue("m1"))
    }

    @Test
    fun aPersonsNewestReactionReplacesTheirEarlierOnes() {
        val changed =
            listOf(original, reaction("r1", grace, "👍", day = 2), reaction("r2", grace, "❤️", day = 3))
                .foldReactions("ada")
        assertEquals(listOf("❤️"), changed.byEmail.getValue("m1").map { it.emoji })
        val sameSecond =
            listOf(original, reaction("r1", grace, "👍", day = 2), reaction("r2", grace, "❤️", day = 2))
                .foldReactions("ada")
        assertEquals(listOf("❤️"), sameSecond.byEmail.getValue("m1").map { it.emoji }, "The later listed one wins")
        val takenBack =
            listOf(original, reaction("r1", grace, "👍", day = 2), reaction("r2", grace, "", day = 3))
                .foldReactions("ada")
        assertEquals(listOf("m1"), takenBack.shown.map { it.id }, "Both reactions stay hidden")
        assertEquals(emptyList(), takenBack.byEmail.getValue("m1"))
    }

    @Test
    fun aReactionThatCannotBeShownStaysAMessage() {
        val elsewhere = reaction("r1", grace, "👍", day = 2, target = "gone@example.org")
        val text = reaction("r2", grace, "Thanks!", day = 3)
        val nobody = reaction("r3", null, "👍", day = 4)
        val folded = listOf(original, elsewhere, text, nobody).foldReactions("ada")
        assertEquals(listOf("m1", "r1", "r2", "r3"), folded.shown.map { it.id })
        assertEquals(emptyMap(), folded.byEmail)
    }
}
