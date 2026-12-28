package com.otusfoss.mail.feature.inbox.data

import com.otusfoss.mail.core.cache.InMemoryMailCache
import com.otusfoss.mail.core.messages.domain.MailScope
import com.otusfoss.mail.core.messages.domain.listedAt
import com.otusfoss.mail.core.messages.domain.pictured
import com.otusfoss.mail.core.reminders.data.DeviceReminders
import com.otusfoss.mail.core.reminders.domain.ReminderReturn
import com.otusfoss.mail.core.reminders.domain.drop
import com.otusfoss.mail.feature.inbox.domain.MailQuery
import com.otusfoss.mail.feature.inbox.domain.MailSource
import com.otusfoss.mail.testing.FakeMailServer
import com.otusfoss.mail.testing.adaLogins
import com.otusfoss.mail.testing.emailAt
import com.otusfoss.mail.testing.noReplyReminder
import com.otusfoss.mail.testing.reminder
import com.otusfoss.mail.testing.source
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.TimeZone
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.time.Instant

/**
 * Sent mail that waits for a reply, in the Inbox's own list. s1 answers m1, whose conversation is in
 * the Inbox, and s2 is alone in Sent.
 */
class NoReplyMailSourceTest {
    private val server =
        FakeMailServer(
            FOLDERS,
            listOf(emailAt("m1", 7), emailAt("m2", 8), sent("s1", 9, thread = "t-m1"), sent("s2", 9)).joinToString(),
        )
    private val reminders = DeviceReminders(store = null)
    private val mails = server.source(adaLogins(), InMemoryMailCache())
    private val source: MailSource = RemindedMailSource(mails, reminders, zone = { TimeZone.UTC }) { MailScope.Inbox }

    private suspend fun rows() = source.messages(MailScope.Inbox, MailQuery()).messages

    private suspend fun inbox() = rows().map { it.emailId }

    @Test
    fun whileItWaitsTheInboxIsAsWithoutIt() =
        runTest {
            val before = rows()
            reminders.set(noReplyReminder("s1", DUE))
            reminders.set(noReplyReminder("s2", DUE))

            assertEquals(listOf("m1", "m2"), inbox())
            assertEquals(before, rows())
            assertEquals(before, source.cached(MailScope.Inbox, MailQuery()).messages)
        }

    @Test
    fun mailThatCameBackAloneIsOnTopAndNamesWhoDidNotReply() =
        runTest {
            reminders.set(returned("s2"))

            assertEquals(listOf("s2", "m1", "m2"), inbox())
            val row = rows().first()
            assertEquals("No reply from Ruby Stein", row.returnedLine)
            assertEquals("ruby@example.org", row.pictured.address)
            assertEquals("10:00", row.listedAt.time)
        }

    @Test
    fun aConversationInTheInboxComesBackAsItsOneRow() =
        runTest {
            reminders.set(returned("s1").copy(threadId = "t-m1"))
            assertEquals(listOf("m1", "m2"), inbox())
            assertEquals(listOf("No reply from Ruby Stein", null), rows().map { it.returnedLine })
        }

    @Test
    fun aCheckThatCameBackShowsAlthoughALaterReminderWaits() =
        runTest {
            val later = reminder("m1", DUE).copy(setMillis = BACK.toEpochMilliseconds() - 1)
            reminders.set(later)
            reminders.set(returned("s1").copy(threadId = "t-m1"))
            assertEquals(listOf("m1", "m2"), inbox())

            reminders.set(later.copy(setMillis = BACK.toEpochMilliseconds() + 1))
            assertEquals(listOf("m2"), inbox())
        }

    @Test
    fun openingClearsTheLineAndKeepsThePlaceAndPicture() =
        runTest {
            reminders.set(returned("s2", opened = true))
            val row = rows().first()
            assertEquals("s2", row.emailId)
            assertNull(row.returnedLine)
            assertEquals("ruby@example.org", row.pictured.address)
        }

    @Test
    fun theRowGoesWithTheReminder() =
        runTest {
            reminders.set(returned("s2"))
            rows()
            reminders.drop(returned("s2").mail)
            assertEquals(listOf("m1", "m2"), inbox())
        }

    private fun returned(
        id: String,
        opened: Boolean = false,
    ) = noReplyReminder(id, BACK).copy(back = ReminderReturn(BACK.toEpochMilliseconds(), inInbox = false, opened))

    private companion object {
        val BACK = Instant.parse("2026-10-18T10:00:00Z")
        val DUE = Instant.parse("2026-10-25T10:00:00Z")
        const val FOLDERS =
            """{"id": "a", "name": "Inbox", "role": "inbox"}, {"id": "s", "name": "Sent", "role": "sent"}"""

        fun sent(
            id: String,
            hour: Int,
            thread: String = "t-$id",
        ) = emailAt(id, hour, "s").replace("t-$id", thread)
    }
}
