package com.otusfoss.mail.feature.inbox.data

import com.otusfoss.core.jmap.login.JmapLogin
import com.otusfoss.mail.core.cache.InMemoryMailCache
import com.otusfoss.mail.core.mailbox.MailboxRole
import com.otusfoss.mail.core.messages.domain.MailScope
import com.otusfoss.mail.core.messages.domain.ReadStatus
import com.otusfoss.mail.core.messages.domain.listedAt
import com.otusfoss.mail.core.reminders.data.DeviceReminders
import com.otusfoss.mail.core.reminders.domain.Reminder
import com.otusfoss.mail.core.reminders.domain.ReminderReturn
import com.otusfoss.mail.core.reminders.domain.Reminders
import com.otusfoss.mail.core.remoteimages.domain.MessageKey
import com.otusfoss.mail.feature.inbox.domain.InboxFilters
import com.otusfoss.mail.feature.inbox.domain.InboxSearch
import com.otusfoss.mail.feature.inbox.domain.InboxSnapshot
import com.otusfoss.mail.feature.inbox.domain.MailQuery
import com.otusfoss.mail.feature.inbox.domain.SearchableMail
import com.otusfoss.mail.testing.ADA_LOGIN
import com.otusfoss.mail.testing.FakeMailServer
import com.otusfoss.mail.testing.adaLogins
import com.otusfoss.mail.testing.at
import com.otusfoss.mail.testing.emailAt
import com.otusfoss.mail.testing.reminder
import com.otusfoss.mail.testing.source
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.TimeZone
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.time.Instant

/** What reminders change in the Inbox's own list, and that no other list changes. */
class RemindedMailSourceTest {
    private val server =
        FakeMailServer(FOLDERS, listOf(emailAt("m1", 8), emailAt("m2", 9), emailAt("r1", 7, "r")).joinToString())
    private val reminders = DeviceReminders(store = null)
    private var limit = 50

    private val source by lazy {
        RemindedMailSource(
            server.source(adaLogins(), InMemoryMailCache(), limit),
            reminders,
            zone = { TimeZone.UTC },
        ) { MailScope.Inbox }
    }

    private suspend fun inbox() = source.messages(MailScope.Inbox, MailQuery()).ids()

    @Test
    fun waitingMailLeavesTheInboxAloneAndStaysInItsFolder() =
        runTest {
            reminders.set(waiting("m2"))

            assertEquals(listOf("m1"), inbox())
            assertEquals(listOf("m1"), source.cached(MailScope.Inbox, MailQuery()).ids())
            assertEquals(listOf("m2", "m1"), source.messages(MailScope.Folder(ADA_LOGIN.id, "a"), MailQuery()).ids())
            val unread = MailQuery(InboxFilters(status = ReadStatus.Unread))
            assertEquals(listOf("m2", "m1"), source.messages(MailScope.Inbox, unread).ids())
        }

    @Test
    fun aReminderCountsForItsOwnAccountOnly() =
        runTest {
            val work = JmapLogin("work", ADA_LOGIN.sessionUrl, ADA_LOGIN.username, "Work")
            val both = server.source(adaLogins(work), InMemoryMailCache(), limit)
            val inbox = RemindedMailSource(both, reminders, zone = { TimeZone.UTC }) { MailScope.Inbox }
            reminders.set(waiting("m2"))

            val rows = inbox.messages(MailScope.Inbox, MailQuery()).messages
            assertEquals(listOf("work"), rows.filter { it.emailId == "m2" }.map { it.location.accountId })
            assertEquals(setOf(ADA_LOGIN.id, "work"), rows.map { it.location.accountId }.toSet())

            val page = RemindersSource(both, reminders) { TimeZone.UTC }.messages(remindersScope, MailQuery())
            assertEquals(listOf(ADA_LOGIN.id), page.messages.map { it.location.accountId })
        }

    @Test
    fun aReplyShowsAWaitingConversationAgain() =
        runTest {
            reminders.set(waiting("m2"))
            inbox()
            server.add(emailAt("m3", 12).replace("t-m3", "t-m2"))

            assertEquals(listOf("m3", "m1"), inbox())
        }

    @Test
    fun returnedMailIsFirstAndNewerMailComesAboveIt() =
        runTest {
            reminders.set(returned("m1", hour = 10))
            val rows = source.messages(MailScope.Inbox, MailQuery()).messages
            assertEquals(listOf("m1", "m2"), rows.map { it.emailId })
            assertEquals(listOf("Reminder", null), rows.map { it.returnedLine })
            assertEquals("10:00", rows.first().listedAt.time)
            assertEquals(rows, SearchableMail(rows.reversed()).matching(InboxSearch()))

            server.add(emailAt("m4", 11))
            assertEquals(listOf("m4", "m1", "m2"), inbox())
        }

    @Test
    fun openingClearsTheLineAndKeepsThePlace() =
        runTest {
            reminders.set(returned("m1", hour = 10, opened = true))
            val row = source.messages(MailScope.Inbox, MailQuery()).messages.first()
            assertEquals("m1", row.emailId)
            assertNull(row.returnedLine)
        }

    @Test
    fun filedMailComesBackToTheListWithoutAMoveAndIsAskedForOnce() =
        runTest {
            reminders.set(returned("r1", hour = 10, inInbox = false))
            val row = source.messages(MailScope.Inbox, MailQuery()).messages.first()
            assertEquals("r1" to "Receipts", row.emailId to row.location.mailbox)
            val asked = asksForR1()

            assertEquals(listOf("r1", "m2", "m1"), inbox())
            assertEquals(asked, asksForR1(), "The device holds it after the first load")
            assertEquals(emptyList(), server.calls("Email/set"))
        }

    @Test
    fun aFailedLookupKeepsTheReminder() =
        runTest {
            inbox()
            reminders.set(returned("r1", hour = 10, inInbox = false))
            server.down = true
            assertEquals(listOf("m2", "m1"), inbox())
            server.down = false
            assertEquals(listOf("r1", "m2", "m1"), inbox())
        }

    @Test
    fun deletedMailDropsItsReminder() =
        runTest {
            reminders.set(returned("gone", hour = 10, inInbox = false))
            assertEquals(listOf("m2", "m1"), inbox())
            assertEquals(emptySet(), reminders.load().keys)
        }

    @Test
    fun mailArchivedElsewhereAfterItCameBackStaysAway() =
        runTest {
            reminders.set(returned("r1", hour = 10, inInbox = true))
            assertEquals(listOf("m2", "m1"), inbox())
            assertEquals(emptySet(), reminders.load().keys)
        }

    @Test
    fun aDraftSentAfterItCameBackLeavesTheList() =
        runTest {
            reminders.set(returned("r1", hour = 10, inInbox = false).copy(draft = true))
            assertEquals(listOf("m2", "m1"), inbox())
            assertEquals(emptySet(), reminders.load().keys)
        }

    @Test
    fun aRowBelowTheLoadedPageWaitsForItsPage() =
        runTest {
            limit = 1
            server.add(emailAt("m0", 7))
            reminders.set(returned("r1", hour = 8, inInbox = false))
            assertEquals(listOf("m2"), inbox())
            assertEquals(listOf("m2", "m1", "r1"), source.more(MailScope.Inbox, MailQuery()).ids())
        }

    @Test
    fun rowsOfBringsWhatTheDeviceLacksAndLeavesOutTrash() =
        runTest {
            server.add(emailAt("x1", 6, "t"))
            val mails = setOf("m1", "r1", "x1", "gone").map { MessageKey(ADA_LOGIN.id, it) }.toSet()
            assertEquals(emptyList(), source.rowsOf(mails, cached = true).ids())
            val found = source.rowsOf(mails, cached = false)
            assertEquals(setOf("m1", "r1"), found.ids().toSet())
            assertEquals(setOf(MessageKey(ADA_LOGIN.id, "gone")), found.gone)
            assertEquals(setOf("m1", "r1"), source.rowsOf(mails, cached = true).ids().toSet())
        }

    @Test
    fun aReturnedMailDeletedElsewhereLeavesItsConversationAsItWas() =
        runTest {
            server.add(emailAt("m0", 7).replace("t-m0", "t-m2"))
            reminders.set(returned("m2", hour = 10))
            assertEquals(listOf("m2", "m1"), inbox())
            server.destroy("m2")

            val rows = source.messages(MailScope.Inbox, MailQuery()).messages

            assertEquals(listOf("m1" to null, "m0" to null), rows.map { it.emailId to it.returnedLine })
            assertEquals(emptySet(), reminders.load().keys)
        }

    @Test
    fun aReturnedMailFiledIntoAShownFolderLosesItsReminder() =
        runTest {
            val scope = MailScope.Roles(listOf(MailboxRole.Inbox), ownFolders = true)
            val list = RemindedMailSource(server.source(adaLogins()), reminders, zone = { TimeZone.UTC }) { scope }
            reminders.set(returned("m1", hour = 10, opened = true))
            assertEquals(listOf("m1", "m2", "r1"), list.messages(scope, MailQuery()).ids())
            server.update("m1") { it.at("mailboxIds/a", JsonNull).at("mailboxIds/r", JsonPrimitive(true)) }

            assertEquals(listOf("m2", "m1", "r1"), list.messages(scope, MailQuery()).ids())
            assertEquals(emptySet(), reminders.load().keys)
        }

    @Test
    fun aReminderSetAgainWhileTheListChecksItsMailStays() =
        runTest {
            val again = waiting("r1").copy(setMillis = at(hour = 11))
            val raced =
                object : Reminders by reminders {
                    override suspend fun change(
                        mail: MessageKey,
                        edit: (Reminder) -> Reminder?,
                    ) {
                        reminders.set(again)
                        reminders.change(mail, edit)
                    }
                }
            val list =
                RemindedMailSource(server.source(adaLogins()), raced, zone = { TimeZone.UTC }) { MailScope.Inbox }
            reminders.set(returned("r1", hour = 10))

            list.messages(MailScope.Inbox, MailQuery())

            assertEquals(listOf(again), reminders.load().values.toList())
        }

    private fun asksForR1() = server.fetchedIds().count { "r1" in it }

    private fun InboxSnapshot.ids() = messages.map { it.emailId }

    private fun waiting(id: String): Reminder =
        reminder(id, Instant.parse("2026-10-19T10:00:00Z")).copy(setMillis = at(hour = 10))

    private fun returned(
        id: String,
        hour: Int,
        inInbox: Boolean = true,
        opened: Boolean = false,
    ) = waiting(id).copy(back = ReminderReturn(at(hour), inInbox, opened))

    private fun at(hour: Int): Long =
        Instant.parse("2026-10-18T${hour.toString().padStart(2, '0')}:00:00Z").toEpochMilliseconds()

    private companion object {
        const val FOLDERS =
            """{"id": "a", "name": "Inbox", "role": "inbox"}, {"id": "r", "name": "Receipts"},
            {"id": "t", "name": "Trash", "role": "trash"}"""
    }
}
