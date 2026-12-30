package com.otusfoss.mail.feature.read.data

import com.otusfoss.core.storage.MarkingTextCipher
import com.otusfoss.mail.core.cache.CacheKind
import com.otusfoss.mail.core.cache.InMemoryMailCache
import com.otusfoss.mail.core.cache.MailCache
import com.otusfoss.mail.core.cache.SealedMailCache
import com.otusfoss.mail.core.dates.data.BrokenCache
import com.otusfoss.mail.testing.DOWNLOAD_SESSION
import com.otusfoss.mail.testing.adaConnections
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Duration.Companion.seconds

/** Whoever [JmapMessageBodies] tells of saved bodies hears of each one, and of no other. */
@OptIn(ExperimentalCoroutinesApi::class)
class SavedBodiesReportTest {
    private val told = mutableListOf<Pair<String, String>>()
    private var requests = 0

    private fun TestScope.bodies(cache: MailCache): JmapMessageBodies {
        val connections =
            adaConnections(DOWNLOAD_SESSION) { request ->
                requests++
                val email =
                    if ("bodyValues" in request) {
                        """{"id":"e1","receivedAt":"2026-10-04T09:30:00Z","attachments":[],
                            "textBody":[{"partId":"1","type":"text/plain"}],"bodyValues":{"1":{"value":"Hi"}}}"""
                    } else {
                        """{"id":"e1","textBody":[{"partId":"1","type":"text/plain","size":2}]}"""
                    }
                """{"methodResponses":[["Email/get",{"state":"e","list":[$email]},"c0"]]}"""
            }
        val saving = CoroutineScope(UnconfinedTestDispatcher(testScheduler))
        return JmapMessageBodies(connections, cache, saving = saving) { _, loginId, emails ->
            told += emails.map { loginId to it.id }
        }
    }

    /** Waits on real time for the fake server's thread, and then gives up. */
    private suspend fun awaitReport() =
        withContext(Dispatchers.Default) {
            withTimeoutOrNull(2.seconds) { while (told.isEmpty()) delay(10) }
        }

    @Test
    fun anOpenedBodyIsReportedOnceItIsSaved() =
        runTest {
            bodies(InMemoryMailCache()).content(OPENED_MESSAGE).toList()
            awaitReport()

            assertEquals(listOf("ada" to "e1"), told)
        }

    @Test
    fun aPrefetchedBodyIsReportedOnceItIsSaved() =
        runTest {
            bodies(InMemoryMailCache()).prefetch(listOf(OPENED_MESSAGE))
            awaitReport()

            assertEquals(listOf("ada" to "e1"), told)
        }

    @Test
    fun onlyABodyThatStillOpensIsNotPrefetchedAgain() =
        runTest {
            val kept = InMemoryMailCache()
            kept.write("ada") { put(CacheKind.Body, "e1", "sealed by a lost key") }
            val cache = SealedMailCache(kept, MarkingTextCipher())

            bodies(cache).prefetch(listOf(OPENED_MESSAGE))
            awaitReport()
            assertEquals(listOf("ada" to "e1"), told)

            val asked = requests
            bodies(cache).prefetch(listOf(OPENED_MESSAGE))
            assertEquals(asked, requests)
        }

    @Test
    fun aBodyThatCouldNotBeSavedIsNotReported() =
        runTest {
            bodies(BrokenCache(writesFail = true)).content(OPENED_MESSAGE).toList()
            awaitReport()

            assertEquals(emptyList(), told)
        }
}
