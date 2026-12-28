package com.otusfoss.mail.core.reminders.data

import com.otusfoss.core.storage.InMemoryStringMapStore
import com.otusfoss.core.storage.StringMapStore
import com.otusfoss.mail.core.messages.domain.Draft
import com.otusfoss.mail.core.messages.domain.DraftSender
import com.otusfoss.mail.core.messages.domain.ReplyWait
import com.otusfoss.mail.core.messages.domain.SentMessage
import com.otusfoss.mail.core.reminders.domain.ReminderStore
import com.otusfoss.mail.core.storage.DeviceStore
import com.otusfoss.mail.feature.compose.domain.MailOutbox
import com.otusfoss.mail.feature.compose.domain.OutboxServer
import com.otusfoss.mail.feature.compose.domain.RemindedSends
import com.otusfoss.mail.feature.compose.domain.SendCheck
import com.otusfoss.mail.testing.FakeScheduledSends
import com.otusfoss.mail.testing.RUBY
import com.otusfoss.mail.testing.reminder
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant

/** The outbox with the store that Remind me uses too: a sent mail's reminder outlives the app, and a stopped send leaves none. */
class NoReplyReminderStoreTest {
    private val map = InMemoryStringMapStore()
    private val server = FakeScheduledSends()
    private val wakes = mutableListOf<Instant>()
    private val copy = SentMessage("ada", "e9", "s1")
    private val draft = Draft("ada", to = listOf(RUBY), subject = "Budget")

    /** The store as a new process opens it. */
    private fun opened() = DeviceReminders(DeviceStore(map, ReminderStore), wakes::add)

    private fun outbox(reminders: DeviceReminders) =
        MailOutbox(
            store = null,
            OutboxServer(DraftSender { _, _, _ -> Result.success(copy) }, { _, _, _ -> SendCheck.NotSent }, server),
            now = { NOW },
            reminders = reminders,
        )

    private suspend fun MailOutbox.send(
        sendAt: Instant? = null,
        holdUntil: Instant? = null,
    ) = add(draft, null, NOW, sendAt, replyWait = ReplyWait.Days(7)).also { send(it, holdUntil) }

    @Test
    fun aRestartKeepsTheReminderWithAllItNeeds() =
        runTest {
            val reminders = opened()
            outbox(reminders).send()
            val kept = opened().load().values
            assertEquals(reminders.load().values.toList(), kept.toList())
            assertEquals(listOf(kept.single().at), wakes)
            assertEquals(ReplyWait.Days(7), outbox(opened()).reminders.replyWait(copy))
        }

    @Test
    fun undoAndACanceledScheduleLeaveNothing() =
        runTest {
            val reminders = opened()
            val outbox = outbox(reminders)
            outbox.cancel(outbox.send(holdUntil = NOW + 10.seconds))
            assertTrue(opened().load().isEmpty(), "Undo took the send back")

            outbox.send(sendAt = NOW + 3.days)
            assertEquals(1, opened().load().size)
            RemindedSends(server, outbox.reminders).cancel(copy)
            assertTrue(opened().load().isEmpty(), "The schedule was canceled")
        }

    @Test
    fun cancelingASendKeepsAReminderTheUserSetOnTheSameMail() =
        runTest {
            val reminders = opened()
            val asked = reminder("e9", NOW + 1.days, loginId = "ada")
            reminders.set(asked)
            RemindedSends(server, outbox(reminders).reminders).cancel(copy)
            assertEquals(listOf(asked), opened().load().values.toList())
        }

    @Test
    fun aRemovedAccountTakesItsRemindersAlong() =
        runTest {
            val reminders = opened()
            outbox(reminders).send()
            reminders.removed("ada")
            assertTrue(opened().load().isEmpty())
        }

    @Test
    fun aFullDeviceSetsNoReminderAndKeepsTheOneOfASentMailToSet() =
        runTest {
            var full = true
            val store =
                object : StringMapStore by map {
                    override fun commit(values: Map<String, String>) = !full && map.commit(values)
                }
            val reminders = DeviceReminders(DeviceStore(store, ReminderStore), wakes::add)
            val asked = reminder("e1", NOW + 1.days, loginId = "ada")
            val outbox = outbox(reminders)

            outbox.send()

            assertFalse(reminders.set(asked))
            assertTrue(reminders.load().isEmpty(), "Nothing shows that would be gone after a restart")
            assertTrue(wakes.isEmpty())
            assertEquals(ReplyWait.Days(7), outbox.reminders.replyWait(copy), "The outbox still has it")
            full = false
            assertTrue(reminders.set(asked))
            assertEquals(listOf(asked), opened().load().values.toList())
        }

    private companion object {
        val NOW = Instant.parse("2026-10-30T12:00:00Z")
    }
}
