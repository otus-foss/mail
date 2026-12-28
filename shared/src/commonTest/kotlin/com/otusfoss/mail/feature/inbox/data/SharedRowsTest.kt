package com.otusfoss.mail.feature.inbox.data

import com.otusfoss.mail.core.cache.InMemoryMailCache
import com.otusfoss.mail.core.mailbox.MailboxRole
import com.otusfoss.mail.core.messages.domain.MailScope
import com.otusfoss.mail.core.messages.domain.ReadStatus
import com.otusfoss.mail.core.messages.domain.TypeFacet
import com.otusfoss.mail.feature.inbox.domain.InboxFilters
import com.otusfoss.mail.feature.inbox.domain.InboxSnapshot
import com.otusfoss.mail.feature.inbox.domain.MailQuery
import com.otusfoss.mail.testing.ADA_LOGIN
import com.otusfoss.mail.testing.FakeMailServer
import com.otusfoss.mail.testing.adaLogins
import com.otusfoss.mail.testing.at
import com.otusfoss.mail.testing.emailAt
import com.otusfoss.mail.testing.source
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** While the Inbox shows the user's own folders, lists offline show the rows that others of their folders loaded. */
class SharedRowsTest {
    private val server =
        FakeMailServer(
            """{"id": "a", "name": "Inbox", "role": "inbox"}, {"id": "b", "name": "Trash", "role": "trash"},
                {"id": "r", "name": "Receipts"}, {"id": "w", "name": "Work"}""",
            listOf(emailAt("m1", 10), emailAt("m2", 9, "r"), emailAt("m3", 8, "w"), emailAt("m4", 7, "r"))
                .joinToString(),
        )
    private var ownFolders = true
    private val source = server.source(adaLogins(), InMemoryMailCache(), limit = 3, ownFolders = { ownFolders })
    private val inbox = MailScope.Roles(listOf(MailboxRole.Inbox), ownFolders = true)
    private val receipts = MailScope.Folder(ADA_LOGIN.id, "r")

    private val InboxSnapshot.ids get() = messages.map { it.emailId }

    private suspend fun offline(scope: MailScope) = source.cached(scope, MailQuery())

    private fun folder(id: String) = Json.parseToJsonElement("""{"id": "$id", "name": "New $id"}""")

    @Test
    fun aFolderNeverOpenedShowsItsRowsOfTheInbox() =
        runTest {
            source.messages(inbox)
            val shown = offline(receipts)
            assertEquals(listOf("m2"), shown.ids)
            assertEquals(listOf("Receipts"), shown.messages.map { it.location.mailbox })
            assertTrue(shown.hasMore, "The Inbox stopped before the folder's older mail")
            source.more(inbox, MailQuery())
            assertEquals(listOf("m2", "m4"), offline(receipts).ids)
            assertFalse(offline(receipts).hasMore)
        }

    @Test
    fun aFolderOpenedBeforeShowsWhatTheInboxLoadedSince() =
        runTest {
            source.messages(receipts)
            server.add(emailAt("new", 11, "r"))
            source.messages(inbox)
            assertEquals(listOf("new", "m2", "m4"), offline(receipts).ids)
        }

    @Test
    fun theInboxShowsWhatAFolderLoadedSince() =
        runTest {
            source.messages(inbox)
            server.add(emailAt("new", 11, "r"))
            source.messages(receipts)
            assertEquals(listOf("new", "m1", "m2", "m3"), offline(inbox).ids)
        }

    @Test
    fun aRowThatLeftTheFolderDoesNotComeBackFromAnotherList() =
        runTest {
            source.messages(receipts)
            source.messages(inbox)
            server.update("m2") { it.at("mailboxIds/r", JsonNull).at("mailboxIds/w", JsonPrimitive(true)) }
            source.messages(receipts)
            assertEquals(listOf("m4"), offline(receipts).ids)
            assertEquals(listOf("m1", "m2", "m3"), offline(inbox).ids)
        }

    @Test
    fun foldersKeptApartByAnEarlierVersionFillTheInboxBeforeItLoads() =
        runTest {
            listOf("a", "r", "w").forEach { source.messages(MailScope.Folder(ADA_LOGIN.id, it)) }
            assertEquals(listOf("m1", "m2", "m3", "m4"), offline(inbox).ids)
            assertEquals(listOf("m1", "m2", "m3"), source.messages(inbox).ids)
        }

    @Test
    fun turningOwnFoldersOnAndOffKeepsRowsOnScreen() =
        runTest {
            source.messages(MailScope.Inbox)
            assertEquals(listOf("m1"), offline(inbox).ids)
            source.messages(inbox)
            server.add(emailAt("new", 11))
            source.messages(inbox)
            assertEquals(listOf("new", "m1"), offline(MailScope.Inbox).ids)
            ownFolders = false
            assertEquals(listOf("new", "m1"), offline(MailScope.Inbox).ids, "Not older than before")
            assertEquals(listOf("new", "m1"), source.messages(MailScope.Inbox).ids)
        }

    @Test
    fun turningOwnFoldersOffOfflineLeavesNoPageEmpty() =
        runTest {
            source.messages(inbox)
            ownFolders = false
            assertEquals(listOf("m1"), offline(MailScope.Inbox).ids)
            assertEquals(listOf("m2"), offline(receipts).ids)
        }

    @Test
    fun anAddedOrRemovedFolderKeepsTheRowsOfTheOthers() =
        runTest {
            val withTrash = MailScope.Roles(listOf(MailboxRole.Inbox, MailboxRole.Trash), ownFolders = true)
            server.add(emailAt("t1", 11, "b"))
            source.messages(inbox)
            assertEquals(listOf("m1", "m2", "m3"), offline(withTrash).ids)
            assertEquals(listOf("t1", "m1", "m2"), source.messages(withTrash).ids)
            assertEquals(listOf("m2"), offline(receipts).ids)
        }

    @Test
    fun aCreatedOrDeletedFolderKeepsTheInboxAsLongAsItWas() =
        runTest {
            (5..9).forEach { server.add(emailAt("m$it", 11 - it)) }
            server.followsQueries = true
            server.refused = setOf("Mailbox/changes")
            val all = (1..9).map { "m$it" }
            source.messages(inbox)
            assertEquals(all.take(6), source.more(inbox, MailQuery()).ids)
            server.mailboxes = JsonArray(server.mailboxes + folder("n"))
            assertEquals(all.take(6), source.messages(inbox).ids)
            assertEquals(all, source.more(inbox, MailQuery()).ids)
            server.mailboxes = JsonArray(server.mailboxes.dropLast(1))
            assertEquals(all, source.messages(inbox).ids)
            server.mailboxes = JsonArray(server.mailboxes + folder("o"))
            source.messages(receipts)
            assertEquals(all, source.more(inbox, MailQuery()).ids, "Scrolled before the Inbox loaded again")
        }

    @Test
    fun withoutTheSettingEachFolderKeepsTheListItsPageShares() =
        runTest {
            ownFolders = false
            val folders = MailScope.Folders(listOf("a", "r").map { MailScope.Folder(ADA_LOGIN.id, it) }.toSet())
            source.messages(folders)
            assertEquals(2, server.calls("Email/query").size)
            source.messages(folders, MailQuery(InboxFilters(types = setOf(TypeFacet.CalendarInvites))))
            server.add(emailAt("new", 11, "r"))
            source.messages(folders, MailQuery(InboxFilters(types = setOf(TypeFacet.CalendarInvites))))
            assertEquals(listOf("m2", "m4"), offline(receipts).ids)
        }

    @Test
    fun aFilteredListGivesNoRowsToOthers() =
        runTest {
            source.messages(inbox, MailQuery(InboxFilters(status = ReadStatus.Unread)))
            assertEquals(emptyList(), offline(receipts).ids)
        }
}
