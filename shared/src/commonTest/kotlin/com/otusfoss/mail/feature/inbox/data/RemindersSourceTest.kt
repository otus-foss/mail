package com.otusfoss.mail.feature.inbox.data

import com.otusfoss.mail.core.messages.domain.MailScope
import com.otusfoss.mail.core.messages.domain.ReadStatus
import com.otusfoss.mail.core.messages.domain.listedAt
import com.otusfoss.mail.core.reminders.data.DeviceReminders
import com.otusfoss.mail.core.reminders.domain.ReminderReturn
import com.otusfoss.mail.feature.inbox.domain.InboxFilters
import com.otusfoss.mail.feature.inbox.domain.InboxSearch
import com.otusfoss.mail.feature.inbox.domain.MailQuery
import com.otusfoss.mail.feature.inbox.domain.SearchableMail
import com.otusfoss.mail.testing.FakeMailServer
import com.otusfoss.mail.testing.INBOX_AND_RECEIPTS
import com.otusfoss.mail.testing.adaLogins
import com.otusfoss.mail.testing.at
import com.otusfoss.mail.testing.emailAt
import com.otusfoss.mail.testing.noReplyReminder
import com.otusfoss.mail.testing.reminder
import com.otusfoss.mail.testing.source
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.TimeZone
import kotlinx.datetime.UtcOffset
import kotlinx.datetime.asTimeZone
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.time.Duration.Companion.days
import kotlin.time.Instant

/** The Reminders page: the mail that waits, from every folder. */
class RemindersSourceTest {
    private val server = FakeMailServer(INBOX_AND_RECEIPTS, emailAt("m1", 8) + ", " + emailAt("r1", 7, "r"))
    private val reminders = DeviceReminders(store = null)
    private val monday = Instant.parse("2026-10-19T10:00:00Z")
    private var zone: TimeZone = TimeZone.UTC
    private val source = RemindersSource(server.source(adaLogins()), reminders) { zone }

    private suspend fun page(filters: InboxFilters = InboxFilters()) =
        source.messages(remindersScope, MailQuery(filters)).messages

    @Test
    fun theMailThatComesBackFirstIsOnTopWithItsTime() =
        runTest {
            reminders.set(reminder("m1", monday + 1.days))
            reminders.set(reminder("r1", monday))

            val rows = page()
            assertEquals(listOf("r1", "m1"), rows.map { it.emailId })
            assertEquals("2026-10-19" to "10:00", rows.first().listedAt.let { it.date to it.time })
            assertEquals(rows, SearchableMail(rows.reversed()).matching(InboxSearch()))
        }

    @Test
    fun sentMailThatWaitsForAReplyIsListedLikeAnyOther() =
        runTest {
            reminders.set(noReplyReminder("m1", monday))
            val row = page().single()
            assertEquals("m1" to "10:00", row.emailId to row.listedAt.time)
            assertNull(row.returnedLine)
        }

    @Test
    fun anotherTimeZoneShowsTheSameMomentInItsOwnTime() =
        runTest {
            reminders.set(reminder("m1", monday))
            zone = UtcOffset(hours = 2).asTimeZone()
            assertEquals("12:00", page().single().listedAt.time)
        }

    @Test
    fun returnedMailAndMailTheServerDeletedAreNotListed() =
        runTest {
            val back = ReminderReturn(monday.toEpochMilliseconds(), inInbox = true)
            reminders.set(reminder("m1", monday).copy(back = back))
            reminders.set(reminder("gone", monday))
            assertEquals(emptyList(), page())
            assertEquals(listOf("m1"), reminders.load().keys.map { it.emailId })
        }

    @Test
    fun mailTrashedElsewhereLeavesThePageOnTheNextLoad() =
        runTest {
            val trash = """{"id": "t", "name": "Trash", "role": "trash"}"""
            val server = FakeMailServer("$INBOX_AND_RECEIPTS, $trash", emailAt("m1", 8))
            val source = RemindersSource(server.source(adaLogins()), reminders) { zone }

            suspend fun page() = source.messages(remindersScope, MailQuery()).messages.map { it.emailId }
            reminders.set(reminder("m1", monday))
            assertEquals(listOf("m1"), page())
            server.update("m1") { it.at("mailboxIds/a", JsonNull).at("mailboxIds/t", JsonPrimitive(true)) }
            assertEquals(emptyList(), page())
        }

    @Test
    fun filtersNarrowThePageAndOtherListsPassThrough() =
        runTest {
            reminders.set(reminder("m1", monday))
            assertEquals(1, page(InboxFilters(status = ReadStatus.Unread)).size)
            assertEquals(0, page(InboxFilters(status = ReadStatus.Read)).size)
            assertEquals(1L, source.count(remindersScope, MailQuery()))
            assertEquals(listOf("m1"), source.messages(MailScope.Inbox, MailQuery()).messages.map { it.emailId })
        }
}
