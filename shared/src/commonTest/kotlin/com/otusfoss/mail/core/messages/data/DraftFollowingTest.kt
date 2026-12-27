package com.otusfoss.mail.core.messages.data

import com.otusfoss.core.storage.InMemoryStringMapStore
import com.otusfoss.mail.core.mail.MailFailure
import com.otusfoss.mail.core.messages.domain.Draft
import com.otusfoss.mail.core.messages.domain.WaitingDraftStore
import com.otusfoss.mail.core.reminders.data.DeviceReminders
import com.otusfoss.mail.core.storage.DeviceStore
import com.otusfoss.mail.testing.reminder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.Instant

/** A reminder stays with its draft through every id the draft gets. */
class DraftFollowingTest {
    private val server = FakeDraftServer()
    private val reminders = DeviceReminders(store = null)
    private val drafts =
        DeviceDrafts(
            server,
            DeviceStore(InMemoryStringMapStore(), WaitingDraftStore),
            io = Dispatchers.Unconfined,
            follower = reminders,
        )
    private val hello = Draft("ada", subject = "Hello")
    private val noon = Instant.parse("2026-10-19T12:00:00Z")

    private suspend fun remindedAfter(id: String): String {
        reminders.set(reminder(id, noon, loginId = "ada").copy(draft = true))
        return id
    }

    private suspend fun reminded() = reminders.load().keys.map { it.emailId }

    @Test
    fun everySaveTakesTheReminderAlong() =
        runTest {
            val first = remindedAfter(drafts.save(hello).getOrThrow())
            val second = drafts.save(hello.copy(emailId = first, body = "More")).getOrThrow()
            assertEquals(listOf(second), reminded())
        }

    @Test
    fun aDraftSavedOfflineKeepsItUntilTheServerHasTheDraftAndAfter() =
        runTest {
            val stored = remindedAfter(drafts.save(hello).getOrThrow())
            server.failure = MailFailure.Unreachable
            val offline = drafts.save(hello.copy(emailId = stored, body = "On the train")).getOrThrow()
            assertEquals(listOf(offline), reminded())

            server.failure = null
            drafts.flush()
            assertEquals(listOf(drafts.list.arrivedAs(offline)), reminded())

            // The open page still names the draft by its device id.
            val next = drafts.save(hello.copy(emailId = offline, body = "At home")).getOrThrow()
            assertEquals(listOf(next), reminded())
        }

    @Test
    fun aRefusedDiscardKeepsIt() =
        runTest {
            val stored = remindedAfter(drafts.save(hello).getOrThrow())
            server.refused = "ada"

            assertTrue(drafts.discard("ada", stored).isFailure)

            assertEquals(listOf(stored), reminded())
        }

    @Test
    fun aDiscardRefusedAfterWaitingKeepsIt() =
        runTest {
            val stored = remindedAfter(drafts.save(hello).getOrThrow())
            server.failure = MailFailure.Unreachable
            drafts.discard("ada", stored).getOrThrow()

            server.failure = null
            server.refused = "ada"
            drafts.flush()

            assertEquals(listOf(stored), reminded())
        }

    @Test
    fun discardingTheDraftDropsIt() =
        runTest {
            drafts.discard("ada", remindedAfter(drafts.save(hello).getOrThrow())).getOrThrow()
            assertEquals(emptyList(), reminded())
        }

    @Test
    fun discardingAnOfflineDraftDropsIt() =
        runTest {
            server.failure = MailFailure.Unreachable
            drafts.discard("ada", remindedAfter(drafts.save(hello).getOrThrow())).getOrThrow()
            assertEquals(emptyList(), reminded())
        }
}
