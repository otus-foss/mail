package com.otusfoss.mail.core.messages.domain

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.hours
import kotlin.time.Instant

class ReplyLookupTest {
    private val sent = Instant.parse("2026-10-30T12:00:00Z")
    private val own = OwnAddresses(mapOf("a1" to listOf("me@example.org"), "a2" to listOf("me@home.example")))
    private val reminder =
        ReplyReminder(
            "a1",
            "e9",
            "m1@otus.mail",
            listOf(MailSender("Mara König", "mara@example.org")),
            sent.toEpochMilliseconds(),
            (sent + 72.hours).toEpochMilliseconds(),
            ReplyWait.Days(3),
        )
    private val reply =
        PossibleReply("mara@example.org", sent + 1.hours, inThread = true, emptyList(), automatic = false)

    private fun answers(reply: PossibleReply) = reminder.isAnsweredBy(reply, own)

    @Test
    fun anyoneElseAnswersInTheThreadOnceTheMailWent() {
        assertTrue(answers(reply))
        assertTrue(answers(reply.copy(sender = "colleague@example.org")), "One reply from anyone is enough")
        assertFalse(answers(reply.copy(receivedAt = sent - 1.hours)), "An earlier message answers nothing")
    }

    @Test
    fun aMessageThatNamesTheMailAnswersFromAnyThread() {
        val elsewhere = reply.copy(inThread = false)
        assertFalse(answers(elsewhere))
        assertTrue(answers(elsewhere.copy(answers = listOf("other@example.org", "m1@otus.mail"))))
        assertTrue(answers(elsewhere.copy(answers = listOf("m1@otus.mail"), receivedAt = sent - 1.hours)))
    }

    @Test
    fun theUsersOwnMailNeverAnswers() {
        assertFalse(answers(reply.copy(sender = "Me@Example.org")))
        assertFalse(answers(reply.copy(sender = "me@home.example", answers = listOf("m1@otus.mail"))))
        assertFalse(answers(reply.copy(sender = "")))
    }

    @Test
    fun automaticMailNeverAnswers() {
        assertFalse(answers(reply.copy(automatic = true, answers = listOf("m1@otus.mail"))))
    }
}
