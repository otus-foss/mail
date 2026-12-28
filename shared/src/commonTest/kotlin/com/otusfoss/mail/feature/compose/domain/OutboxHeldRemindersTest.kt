package com.otusfoss.mail.feature.compose.domain

import com.otusfoss.core.storage.InMemoryStringMapStore
import com.otusfoss.mail.core.messages.domain.Draft
import com.otusfoss.mail.core.messages.domain.DraftSender
import com.otusfoss.mail.core.messages.domain.MailSender
import com.otusfoss.mail.core.messages.domain.ReplyWait
import com.otusfoss.mail.core.messages.domain.SentMessage
import com.otusfoss.mail.core.reminders.domain.Reminder
import com.otusfoss.mail.core.reminders.domain.ReminderReason
import com.otusfoss.mail.core.storage.DeviceStore
import com.otusfoss.mail.testing.FakeReminders
import com.otusfoss.mail.testing.FakeScheduledSends
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant

/** The reply reminder of a message the server holds for Undo. */
class OutboxHeldRemindersTest {
    private val reminders = FakeReminders()
    private var now = NOW
    private val draft = Draft("a1", to = listOf(MailSender("Ruby Stein", "ruby@example.org")), emailId = "d1")

    private val outbox =
        MailOutbox(
            DeviceStore(InMemoryStringMapStore(), OutboxStore),
            OutboxServer(
                DraftSender { _, _, _ -> Result.success(SentMessage("a1", "e9", "s1")) }.storingCopy("e9"),
                { _, _, _ -> SendCheck.NotSent },
                FakeScheduledSends(),
            ),
            now = { now },
            reminders = reminders,
        )

    private suspend fun hold(): String {
        val id = outbox.add(draft, null, NOW + 15.seconds, replyWait = ReplyWait.Days(7))
        outbox.send(id, holdUntil = RELEASE)
        return id
    }

    private fun sentAt() = assertIs<ReminderReason.NoReply>(reminders.set.single().reason).sentAt

    @Test
    fun theWaitForAReplyStartsWhenTheHoldEnds() =
        runTest {
            hold()
            assertEquals(RELEASE, sentAt())
        }

    @Test
    fun aMessageSentEarlyWaitsFromThenOn() =
        runTest {
            val id = hold()
            now = NOW + 5.seconds
            outbox.sendNow(id)
            assertEquals(now, sentAt())
        }

    @Test
    fun undoBringsBackTheReminderTheUserSetOnTheDraft() =
        runTest {
            // The sender moves a draft's reminder to the copy it stores.
            val asked = Reminder("a1", "e9", RELEASE.toEpochMilliseconds(), NOW.toEpochMilliseconds(), draft = true)
            reminders.set(asked)

            outbox.cancel(hold())

            assertEquals(listOf(asked), reminders.set)
        }

    private companion object {
        val NOW = Instant.parse("2026-11-25T12:00:00Z")
        val RELEASE = NOW + 17.seconds
    }
}
