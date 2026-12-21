package com.otusfoss.mail.feature.folders.data

import com.otusfoss.mail.core.cache.InMemoryMailCache
import com.otusfoss.mail.core.mailbox.Mailboxes
import com.otusfoss.mail.testing.adaConnections
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class JmapFolderCacheTest {
    private val cache = InMemoryMailCache()
    private var calls = 0
    private val bodies = mutableListOf<String>()

    private fun repository(): JmapFolderRepository {
        val connections =
            adaConnections { body ->
                calls++
                bodies += body
                """{"methodResponses": [["Mailbox/get", {"state": "m", "list": [
                   {"id": "a", "name": "Inbox", "role": "inbox", "unreadEmails": 3, "totalEmails": 9},
                   {"id": "r", "name": "Receipts", "parentId": "a"}]}, "c0"]]}"""
            }
        return JmapFolderRepository(connections, Mailboxes(cache))
    }

    @Test
    fun anAccountNeverLoadedHasNoCachedFolders() =
        runTest {
            val cached = repository().cachedAccounts().single()
            assertEquals("ada", cached.accountId)
            assertTrue(cached.folders.isEmpty())
            assertEquals(0, calls)
        }

    @Test
    fun loadedMailboxesComeBackFromTheDeviceWithTheirCounts() =
        runTest {
            repository().accounts()
            assertEquals(setOf("a", "r"), Mailboxes(cache).cached("ada").map { it.id }.toSet())
            val callsBefore = calls
            val cached = repository().cachedAccounts().single()
            assertEquals(callsBefore, calls, "The cached load asks no server")
            assertEquals(3, cached.inbox?.unread)
            assertEquals("a", cached.folder("r")?.parentId)
        }

    @Test
    fun aLoadAfterTheFirstAsksForTheChangesSinceTheSavedState() =
        runTest {
            repository().accounts()
            repository().accounts()
            val again = bodies.first { "Mailbox/changes" in it }
            assertTrue("\"sinceState\":\"m\"" in again, "The folders saved the state they matched")
        }
}
