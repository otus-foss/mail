package com.otusfoss.mail.feature.compose.domain

import com.otusfoss.core.storage.InMemoryStringMapStore
import com.otusfoss.mail.core.mail.MailFailure
import com.otusfoss.mail.core.messages.domain.Draft
import com.otusfoss.mail.core.messages.domain.DraftSender
import com.otusfoss.mail.core.messages.domain.MailSender
import com.otusfoss.mail.core.messages.domain.ReplyWait
import com.otusfoss.mail.core.messages.domain.SendCancel
import com.otusfoss.mail.core.messages.domain.SendException
import com.otusfoss.mail.core.messages.domain.SendFailure
import com.otusfoss.mail.core.messages.domain.SentMessage
import com.otusfoss.mail.core.messages.domain.remindAt
import com.otusfoss.mail.core.reminders.domain.Reminder
import com.otusfoss.mail.core.reminders.domain.ReminderReason
import com.otusfoss.mail.core.storage.DeviceStore
import com.otusfoss.mail.testing.FakeReminders
import com.otusfoss.mail.testing.FakeScheduledSends
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant
import kotlinx.datetime.toLocalDateTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant

/** The outbox sets a message's reminder once the server has it, and leaves none behind for one that never goes. */
class OutboxRemindersTest {
    private val store = InMemoryStringMapStore()
    private val server = FakeScheduledSends()
    private val reminders = FakeReminders()
    private var sends = 0
    private var failure: SendFailure? = null
    private var check = SendCheck.NotSent
    private var now = NOW
    private val ruby = MailSender("Ruby Stein", "ruby@example.org")
    private val draft = Draft("a1", to = listOf(ruby), subject = "Budget", emailId = "d1")
    private val copy = SentMessage("a1", "e9", "s1")

    private val sender =
        DraftSender { _, _, _ ->
            sends++
            failure?.let { Result.failure(SendException(it)) } ?: Result.success(copy)
        }

    private fun outbox() =
        MailOutbox(
            DeviceStore(store, OutboxStore),
            OutboxServer(sender.storingCopy("e9"), { _, _, _ -> check }, server),
            now = { now },
            reminders = reminders,
        )

    private val Reminder.noReply get() = assertIs<ReminderReason.NoReply>(reason)

    private fun saved() = OutboxStore.ENTRIES.of(store.saved).orEmpty()

    private suspend fun MailOutbox.addReminding(
        due: Instant = NOW,
        sendAt: Instant? = null,
    ) = add(draft, null, due, sendAt, replyWait = ReplyWait.Days(7))

    private suspend fun MailOutbox.hold(): String {
        val id = addReminding(due = NOW + 15.seconds)
        assertTrue(send(id, holdUntil = NOW + 17.seconds).isSuccess)
        return id
    }

    private fun aWeekAfter(sentAt: Instant): Instant {
        val zone = TimeZone.currentSystemDefault()
        return ReplyWait.Days(7).remindAt(sentAt.toLocalDateTime(zone)).toInstant(zone)
    }

    @Test
    fun aSentMessageSetsItsReminder() =
        runTest {
            val outbox = outbox()
            val id = outbox.addReminding()
            assertTrue(reminders.set.isEmpty(), "Nothing waits for a reply before the message goes")
            outbox.send(id)
            val reminder = reminders.set.single()
            val reason = reminder.noReply
            assertEquals("e9", reminder.emailId)
            assertEquals("$id@otus.mail", reason.messageId)
            assertEquals(listOf(ruby), reason.recipients)
            assertEquals(NOW, reason.sentAt)
            assertEquals(aWeekAfter(NOW), reminder.at)
            assertTrue(saved().isEmpty())
        }

    @Test
    fun aCopyToTheUsersOwnAddressIsNotWaitedFor() =
        runTest {
            val me = MailSender("Ada", "ada@example.org")
            val copied = draft.copy(from = me, cc = listOf(me.copy(address = "Ada@Example.org")))
            val outbox = outbox()
            outbox.send(outbox.add(copied, null, NOW, replyWait = ReplyWait.Days(7)))
            assertEquals(
                listOf(ruby),
                reminders.set
                    .single()
                    .noReply.recipients,
            )
        }

    @Test
    fun aMessageThatWentIsNotLostWithItsAccountWhileItsReminderIsUnset() =
        runTest {
            reminders.fails = true
            val outbox = outbox()
            outbox.send(outbox.addReminding())
            assertEquals(1, saved().size)
            assertEquals(0, outbox.unsentCount(draft.accountId))
        }

    @Test
    fun aMessageWithoutAWaitSetsNone() =
        runTest {
            val outbox = outbox()
            outbox.send(outbox.add(draft, null, NOW))
            assertEquals(0, reminders.tries)
        }

    @Test
    fun aScheduledMessageCountsFromItsOwnTimeAndCancelingItDropsTheReminder() =
        runTest {
            val outbox = outbox()
            val monday = NOW + 3.days
            outbox.send(outbox.addReminding(sendAt = monday))
            assertEquals(
                monday,
                reminders.set
                    .single()
                    .noReply.sentAt,
            )
            assertEquals(aWeekAfter(monday), reminders.set.single().at)
            assertEquals(ReplyWait.Days(7), outbox.reminders.replyWait(copy), "Edit opens with the wait it had")

            val scheduled = RemindedSends(server, outbox.reminders)
            server.cancelOutcome = SendCancel.Waiting
            scheduled.cancel(copy)
            assertEquals(1, reminders.set.size, "It still goes, so its reminder stays")
            server.cancelOutcome = SendCancel.Stopped
            scheduled.cancel(copy)
            assertTrue(reminders.set.isEmpty())
            assertNull(outbox.reminders.replyWait(copy))
        }

    @Test
    fun undoOfAHeldMessageDropsTheReminder() =
        runTest {
            val outbox = outbox()
            val id = outbox.hold()
            assertEquals(1, reminders.set.size, "The server sends it without the app, so the reminder is set now")
            assertEquals(SendCancel.Stopped, outbox.cancel(id))
            assertTrue(reminders.set.isEmpty())
        }

    @Test
    fun undoThatComesTooLateKeepsTheReminder() =
        runTest {
            val outbox = outbox()
            val id = outbox.hold()
            server.cancelOutcome = SendCancel.Final
            assertEquals(SendCancel.Final, outbox.cancel(id))
            assertEquals(1, reminders.set.size, "The mail went, so it still waits for a reply")
            assertTrue(saved().isEmpty())
        }

    @Test
    fun aRefusedEarlySendDropsTheReminder() =
        runTest {
            val outbox = outbox()
            val id = outbox.hold()
            server.sendNowFailure = SendFailure.Recipients
            assertTrue(outbox.sendNow(id).isFailure)
            assertTrue(reminders.set.isEmpty())
            assertEquals(ReplyWait.Days(7), outbox().offers().single().replyWait, "Opening it again keeps the wait")
        }

    @Test
    fun aSendWhoseAnswerWasLostSetsTheReminderOnceItIsFound() =
        runTest {
            failure = SendFailure.Mail(MailFailure.Unreachable)
            val outbox = outbox()
            outbox.send(outbox.addReminding())
            assertTrue(reminders.set.isEmpty(), "Nobody knows yet whether it went")

            check = SendCheck.Sent
            now = NOW + 5.minutes
            outbox().resume()
            assertEquals(
                NOW,
                reminders.set
                    .single()
                    .noReply.sentAt,
                "It waits from the try that went",
            )
            assertEquals("e9", reminders.set.single().emailId)
            assertTrue(saved().isEmpty())
        }

    @Test
    fun aRefusedSendThatWentAllTheSameSetsTheReminder() =
        runTest {
            failure = SendFailure.Mail(MailFailure.ServerProblem)
            val outbox = outbox()
            outbox.send(outbox.addReminding())
            check = SendCheck.Sent
            now = NOW + 5.minutes
            outbox().resume()
            assertEquals(1, reminders.set.size)
            assertEquals(1, sends)
        }

    @Test
    fun onlyTheReminderIsTriedAgainAfterItFails() =
        runTest {
            reminders.fails = true
            val outbox = outbox()
            val id = outbox.addReminding()
            assertTrue(outbox.send(id).isSuccess, "The message went")
            assertFalse(outbox.reminders.set(id))
            assertTrue(outbox.offers().isEmpty(), "The send's own toast already told the user")
            assertEquals(SendCancel.Final, outbox.cancel(id), "Nothing is left to take back")
            assertFalse(outbox.waiting(), "The server has nothing more to answer")

            val restarted = outbox()
            restarted.resume()
            assertEquals(listOf(id), restarted.offers().map { it.id }, "A restart offers it again")
            reminders.fails = false
            assertTrue(restarted.reminders.set(id))
            assertEquals(1, sends, "The message never goes twice")
            assertEquals(
                NOW,
                reminders.set
                    .single()
                    .noReply.sentAt,
            )
            assertTrue(saved().isEmpty())
        }

    @Test
    fun aHeldMessageWhoseReminderFailedTriesAgainWhenItsHoldEnds() =
        runTest {
            reminders.fails = true
            val outbox = outbox()
            outbox.hold()
            assertEquals(copy, saved().single().held, "Undo still works")
            reminders.fails = false
            now = NOW + 20.seconds
            outbox().resume()
            assertEquals(1, reminders.set.size)
            assertTrue(saved().isEmpty())
        }

    @Test
    fun cancelingAScheduledMessageWhoseReminderFailedLeavesNothingToRetry() =
        runTest {
            reminders.fails = true
            val outbox = outbox()
            val id = outbox.addReminding(sendAt = NOW + 3.days)
            outbox.send(id)
            RemindedSends(server, outbox.reminders).cancel(copy)
            assertTrue(saved().isEmpty())
            reminders.fails = false
            outbox.reminders.set(id)
            assertTrue(reminders.set.isEmpty())
        }

    @Test
    fun entriesSavedBeforeRemindersStillRead() {
        val old = """[{"id":"o1","draft":{"accountId":"a1"},"dueMillis":0}]"""
        val entry =
            OutboxStore.ENTRIES
                .of(mapOf(OutboxStore.ENTRIES.key to old))
                .orEmpty()
                .single()
        assertNull(entry.replyWait)
        assertNull(entry.reminder)
    }

    private companion object {
        val NOW = Instant.parse("2026-10-30T12:00:00Z")
    }
}
