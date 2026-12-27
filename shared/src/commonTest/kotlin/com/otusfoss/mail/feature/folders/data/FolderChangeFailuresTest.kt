package com.otusfoss.mail.feature.folders.data

import com.otusfoss.core.jmap.JmapClient
import com.otusfoss.core.jmap.JmapConnections
import com.otusfoss.core.storage.InMemoryStringMapStore
import com.otusfoss.mail.core.cache.InMemoryMailCache
import com.otusfoss.mail.core.mailbox.Mailboxes
import com.otusfoss.mail.core.storage.DeviceStore
import com.otusfoss.mail.feature.folders.domain.FolderChangeStore
import com.otusfoss.mail.feature.folders.domain.FolderOutcome
import com.otusfoss.mail.testing.adaLogins
import com.otusfoss.mail.testing.stalwartAnswering
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest
import kotlinx.io.IOException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** A folder change made offline outlasts one unclear or busy answer and goes once the server takes it. */
class FolderChangeFailuresTest {
    private val cache = InMemoryMailCache()
    private val map = InMemoryStringMapStore()
    private val sets = mutableListOf<String>()
    private var down = false
    private var failure: Pair<HttpStatusCode, String>? = null
    private lateinit var waiting: WaitingFolderChanges
    private val repository = repository()

    private fun repository(): JmapFolderRepository {
        val connections = JmapConnections(JmapClient(stalwartAnswering(api = ::answer)), adaLogins())
        val mailboxes = Mailboxes(cache)
        val store = DeviceStore(map, FolderChangeStore)
        waiting = WaitingFolderChanges(connections, mailboxes, store, {}, Dispatchers.Unconfined)
        return JmapFolderRepository(connections, mailboxes, waiting)
    }

    private fun answer(body: String): Pair<HttpStatusCode, String> {
        if (down) throw IOException("The network is down")
        if ("Mailbox/set" !in body) return HttpStatusCode.OK to MAILBOXES
        sets += body
        return failure ?: (HttpStatusCode.OK to UPDATED)
    }

    @Test
    fun aRenameMadeOfflineOutlastsOneHttp500() =
        runTest {
            assertTheRenameOutlasts(HttpStatusCode.InternalServerError to "")
        }

    @Test
    fun aRenameMadeOfflineOutlastsAConcurrencyLimit() =
        runTest {
            assertTheRenameOutlasts(HttpStatusCode.BadRequest to LIMIT)
        }

    @Test
    fun aBusyServerAsksForAnotherTryInTheBackground() =
        runTest {
            val folder = requireNotNull(repository.accounts().single().folder("r"))
            down = true
            repository.rename(folder, "Bills")
            down = false

            failure = HttpStatusCode.TooManyRequests to ""
            assertTrue(waiting.flush())
            failure = HttpStatusCode.ServiceUnavailable to ""
            assertTrue(waiting.flush())
            failure = HttpStatusCode.Unauthorized to ""
            assertFalse(waiting.flush(), "A sign-in waits for the user")
        }

    private suspend fun assertTheRenameOutlasts(failed: Pair<HttpStatusCode, String>) {
        val folder = requireNotNull(repository.accounts().single().folder("r"))
        down = true
        assertEquals(FolderOutcome.Done("r"), repository.rename(folder, "Bills"))
        down = false

        failure = failed
        repository.accounts()
        failure = null
        repository.accounts()

        assertEquals(2, sets.size, "The rename went again after the failed call")
        assertTrue("\"name\":\"Bills\"" in sets.last(), sets.last())
        assertEquals(emptyMap(), map.read(), "Nothing waits any more")
    }

    private companion object {
        const val MAILBOXES =
            """{"methodResponses": [["Mailbox/get", {"state": "m", "list": [
               {"id": "a", "name": "Inbox", "role": "inbox"}, {"id": "r", "name": "Receipts"}]}, "c0"]]}"""
        const val UPDATED =
            """{"methodResponses": [["Mailbox/set", {"newState": "m2", "updated": {"r": null}}, "c0"]]}"""
        const val LIMIT =
            """{"type": "urn:ietf:params:jmap:error:limit", "limit": "maxConcurrentRequests", "status": 400}"""
    }
}
