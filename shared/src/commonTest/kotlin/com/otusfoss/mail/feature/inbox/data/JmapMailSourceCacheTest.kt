package com.otusfoss.mail.feature.inbox.data

import com.otusfoss.mail.core.cache.InMemoryMailCache
import com.otusfoss.mail.core.mail.LIST_ID_PROPERTY
import com.otusfoss.mail.core.mail.MailFailure
import com.otusfoss.mail.core.messages.domain.MailScope
import com.otusfoss.mail.core.messages.domain.ReadStatus
import com.otusfoss.mail.core.messages.domain.SizeFilter
import com.otusfoss.mail.core.messages.domain.TypeFacet
import com.otusfoss.mail.feature.inbox.domain.InboxFilters
import com.otusfoss.mail.feature.inbox.domain.MailQuery
import com.otusfoss.mail.testing.FakeMailServer
import com.otusfoss.mail.testing.INBOX_AND_RECEIPTS
import com.otusfoss.mail.testing.adaLogins
import com.otusfoss.mail.testing.emailAt
import com.otusfoss.mail.testing.source
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/** The inbox list kept on the device, synced by changes, and loaded a page at a time. */
class JmapMailSourceCacheTest {
    private val store = adaLogins()
    private val cache = InMemoryMailCache()
    private val server = FakeMailServer(INBOX_AND_RECEIPTS, emailAt("m1", 10) + ", " + emailAt("m2", 9))
    private val source = server.source(store, cache)
    private val query = MailQuery()

    private suspend fun loaded() = source.messages(MailScope.Inbox, query).messages.map { it.emailId }

    /** The ids each new `Email/get` of rows asked for since [from] calls. */
    private fun rowFetches(from: Int) =
        server.calls
            .drop(from)
            .filter { (name, arguments) -> name == "Email/get" && "preview" in arguments.properties }
            .flatMap { (it.second["ids"] as JsonArray).map { id -> (id as JsonPrimitive).content } }
            .toSet()

    @Test
    fun cachedShowsTheLastLoadWithoutTheServer() =
        runTest {
            assertTrue(
                server
                    .source(store, cache)
                    .cached(MailScope.Inbox, query)
                    .messages
                    .isEmpty(),
            )
            val shown = source.messages(MailScope.Inbox, query).messages
            server.down = true
            val calls = server.calls.size
            val restarted = server.source(store, cache).cached(MailScope.Inbox, query)
            assertEquals(shown, restarted.messages)
            assertEquals(calls, server.calls.size, "Nothing is asked of the server")
        }

    @Test
    fun listsKeptPerFolderShowUnderAFilterAcrossThem() =
        runTest {
            val both = FakeMailServer(INBOX_AND_RECEIPTS, emailAt("m1", 10) + ", " + emailAt("m3", 8, "r"))
            val source = both.source(store, cache)
            val large = MailQuery(filters = InboxFilters(size = SizeFilter.Over1Mb))
            // A folder page saves the list of its one mailbox, as older apps did for every mailbox.
            val apart = listOf("a", "r").flatMap { source.messages(MailScope.Folder("ada", it), large).messages }
            both.down = true
            val together = source.cached(MailScope.AllMail, large).messages
            assertEquals(apart.map { it.emailId }.sorted(), together.map { it.emailId }.sorted())
            assertEquals(2, together.size)
        }

    @Test
    fun aNewFilterShowsTheCachedMatchesWithoutTheServer() =
        runTest {
            server.update("m2") { JsonObject(it + ("keywords" to JsonObject(mapOf(SEEN to JsonPrimitive(true))))) }
            loaded()
            server.down = true
            val unread = MailQuery(filters = InboxFilters(status = ReadStatus.Unread))
            assertEquals(listOf("m1"), source.cached(MailScope.Inbox, unread).messages.map { it.emailId })
            val large = MailQuery(filters = InboxFilters(size = SizeFilter.Over1Mb))
            assertTrue(source.cached(MailScope.Inbox, large).messages.isEmpty(), "The device keeps no sizes")
        }

    @Test
    fun newslettersAServerCannotFindComeFromTheRowsOnTheDevice() =
        runTest {
            server.ignoresHeaders = true
            server.update("m2") { JsonObject(it + (LIST_ID_PROPERTY to JsonPrimitive("<news.example.org>"))) }
            loaded()
            val newsletters = MailQuery(filters = InboxFilters(types = setOf(TypeFacet.Newsletters)))
            val shown = source.messages(MailScope.Inbox, newsletters)
            assertEquals(listOf("m2"), shown.messages.map { it.emailId })
            assertFalse(shown.hasMore)
            assertEquals(1L, source.count(MailScope.Inbox, newsletters))
        }

    @Test
    fun anUnchangedRefreshReadsNoEmails() =
        runTest {
            loaded()
            val requests = server.bodies.size
            val calls = server.calls.size
            assertEquals(listOf("m1", "m2"), loaded())
            assertEquals(emptySet(), rowFetches(calls))
            assertEquals(1, server.bodies.size - requests, "Changes with the mailboxes and the list")
            assertTrue(server.calls.drop(calls).any { it.first == "Email/changes" })
        }

    @Test
    fun changesPatchTheList() =
        runTest {
            loaded()
            val calls = server.calls.size
            server.update("m1") { JsonObject(it + ("keywords" to JsonObject(mapOf(SEEN to JsonPrimitive(true))))) }
            server.destroy("m2")
            server.add(emailAt("m3", 11))
            val messages = source.messages(MailScope.Inbox, query).messages
            assertEquals(listOf("m3", "m1"), messages.map { it.emailId })
            assertFalse(messages.last().attributes.unread)
            assertEquals(setOf("m3"), rowFetches(calls), "Only new rows are read in full")
        }

    @Test
    fun forgottenStatesBringEveryRowUpToDate() =
        runTest {
            loaded()
            val calls = server.calls.size
            server.forgotStates = true
            server.update("m2") { JsonObject(it + ("keywords" to JsonObject(mapOf(SEEN to JsonPrimitive(true))))) }
            val messages = source.messages(MailScope.Inbox, query).messages
            assertEquals(listOf(true, false), messages.map { it.attributes.unread })
            assertEquals(emptySet(), rowFetches(calls), "The rows on the device only need their marks")
        }

    @Test
    fun moreAppendsTheNextPageUntilTheEnd() =
        runTest {
            val server = FakeMailServer(INBOX_AND_RECEIPTS, (1..5).joinToString { emailAt("m$it", 10 - it) })
            val source = server.source(store, cache, limit = 2)
            val first = source.messages(MailScope.Inbox, query)
            assertEquals(listOf("m1", "m2"), first.messages.map { it.emailId })
            assertTrue(first.hasMore)
            val second = source.more(MailScope.Inbox, query).messages.map { it.emailId }
            assertEquals(listOf("m1", "m2", "m3", "m4"), second)
            val last = source.more(MailScope.Inbox, query)
            assertEquals(5, last.messages.size)
            assertFalse(last.hasMore)
            val refreshed = source.messages(MailScope.Inbox, query)
            assertEquals(5, refreshed.messages.size, "A refresh keeps the pages loaded so far")
            assertEquals(JsonPrimitive(5), server.calls("Email/query").last()["limit"])
        }

    @Test
    fun anUnreachableLoginKeepsItsCachedRows() =
        runTest {
            val shown = source.messages(MailScope.Inbox, query).messages
            server.down = true
            val snapshot = source.messages(MailScope.Inbox, query)
            assertEquals(shown, snapshot.messages)
            val unavailable = snapshot.unavailable.single()
            assertEquals("Ada" to MailFailure.Unreachable, unavailable.name to unavailable.reason)
            assertNotNull(unavailable.syncedAt, "The notice says when the account last loaded")
        }

    private val JsonObject.properties: List<String>
        get() = (get("properties") as? JsonArray)?.map { (it as JsonPrimitive).content }.orEmpty()

    private companion object {
        const val SEEN = "\$seen"
    }
}
