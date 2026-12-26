package com.otusfoss.mail.core.reminders.domain

import com.otusfoss.mail.core.messages.domain.ReplyWait
import com.otusfoss.mail.testing.RUBY
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.hours
import kotlin.time.Instant

class ReplyLookupTest {
    private val sent = Instant.parse("2026-10-30T12:00:00Z")
    private val reason =
        ReminderReason.NoReply(
            "m1@otus.mail",
            listOf(RUBY),
            sent.toEpochMilliseconds(),
            ReplyWait.Days(3),
        )
    private val reply =
        PossibleReply("ruby@example.org", sent + 1.hours, inThread = true, emptyList(), automatic = false)

    private fun answers(reply: PossibleReply) = reason.mayBeAnsweredBy(reply)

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
    fun automaticMailAndMailWithoutASenderNeverAnswer() {
        assertFalse(answers(reply.copy(automatic = true, answers = listOf("m1@otus.mail"))))
        assertFalse(answers(reply.copy(sender = "")))
    }
}
