package com.otusfoss.mail.feature.inbox.data

import com.otusfoss.mail.core.cache.InMemoryMailCache
import com.otusfoss.mail.core.messages.domain.MailScope
import com.otusfoss.mail.feature.inbox.domain.InboxSearch
import com.otusfoss.mail.feature.inbox.domain.InboxSnapshot
import com.otusfoss.mail.feature.inbox.domain.MailQuery
import com.otusfoss.mail.testing.ADA_LOGIN
import com.otusfoss.mail.testing.FakeMailServer
import com.otusfoss.mail.testing.adaLogins
import com.otusfoss.mail.testing.emailAt
import com.otusfoss.mail.testing.source
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.JsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class JmapMailSearchTest {
    private val folders =
        """{"id": "a", "name": "Inbox", "role": "inbox"}, {"id": "b", "name": "Trash", "role": "trash"}""" +
            (1..30).joinToString("") { """, {"id": "f$it", "name": "Folder $it"}""" }
    private val server =
        FakeMailServer(
            folders,
            listOf(
                emailAt("m1", 10),
                emailAt("m2", 9, "f7"),
                emailAt("m3", 8, "f8"),
                emailAt("m4", 7, "b"),
            ).joinToString(),
        )
    private val cache = InMemoryMailCache()
    private val source = server.source(adaLogins(), cache)

    private suspend fun search(
        limit: Int = 50,
        search: InboxSearch = InboxSearch(query = "lake plans"),
    ): InboxSnapshot = source.search(MailScope.AllMail, MailQuery(), search, limit)

    private val InboxSnapshot.ids get() = messages.map { it.emailId }

    @Test
    fun oneQueryLooksThroughEveryFolderButTheBins() =
        runTest {
            val found = search()
            assertEquals(listOf("m1", "m2", "m3"), found.ids)
            assertEquals("Folder 7", found.messages[1].location.mailbox)
            val query = server.calls("Email/query").single()
            assertNull(query["calculateTotal"], "A total costs the server more than the rows")
            assertEquals(JsonPrimitive(true), query["collapseThreads"])
            val filter = query["filter"].toString()
            assertTrue("""{"text":"lake"},{"text":"plans"}""" in filter, "Each word is a condition of its own")
            assertFalse("""{"inMailbox":"b"}""" in filter)
        }

    @Test
    fun mailTheDeviceHasIsNotLoadedAgain() =
        runTest {
            source.messages(MailScope.Inbox)
            val before = server.fetchedIds().size
            search()
            assertEquals(
                setOf("m2", "m3"),
                server
                    .fetchedIds()
                    .drop(before)
                    .flatten()
                    .toSet(),
            )
            val requests = server.bodies.size
            search(search = InboxSearch(query = "lake plan"))
            assertEquals(requests + 1, server.bodies.size, "Only the query, once the mail is here")
        }

    @Test
    fun aSearchKeepsItsMailButNoListOfItsOwn() =
        runTest {
            search()
            assertTrue(cache.listingUse(ADA_LOGIN.id).isEmpty())
        }

    @Test
    fun aFullPageSaysThereIsMore() =
        runTest {
            val first = search(limit = 2)
            assertEquals(listOf("m1", "m2"), first.ids)
            assertTrue(first.hasMore)
            assertFalse(search(limit = 4).hasMore)
        }

    @Test
    fun aServerOutOfReachIsNamed() =
        runTest {
            source.messages(MailScope.Inbox)
            server.down = true
            val found = search()
            assertEquals(emptyList(), found.ids)
            assertEquals(listOf(ADA_LOGIN.name), found.unavailable.map { it.name })
        }

    @Test
    fun anAccountThatFailsLeavesTheOthersMail() =
        runTest {
            val grace = ADA_LOGIN.copy(id = "grace", name = "Grace", username = "grace@example.org")
            val both = server.source(adaLogins().apply { save(grace, "wrong") }, cache)
            val found = both.search(MailScope.AllMail, MailQuery(), InboxSearch(query = "lake"), limit = 50)
            assertEquals(listOf("m1", "m2", "m3"), found.ids)
            assertEquals(listOf("Grace"), found.unavailable.map { it.name })
        }
}
