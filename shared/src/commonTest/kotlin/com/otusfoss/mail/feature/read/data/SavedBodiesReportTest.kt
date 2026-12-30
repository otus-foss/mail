package com.otusfoss.mail.feature.read.data

import com.otusfoss.core.scheduling.CpuScheduler
import com.otusfoss.core.scheduling.WorkPriority
import com.otusfoss.mail.core.cache.InMemoryMailCache
import com.otusfoss.mail.core.cache.MailCache
import com.otusfoss.mail.core.dates.data.BrokenCache
import com.otusfoss.mail.testing.DOWNLOAD_SESSION
import com.otusfoss.mail.testing.adaConnections
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.ContinuationInterceptor
import kotlin.coroutines.CoroutineContext
import kotlin.coroutines.EmptyCoroutineContext
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Duration.Companion.seconds

/** Whoever [JmapMessageBodies] tells of saved bodies hears of each one, and of no other. */
@OptIn(ExperimentalCoroutinesApi::class)
class SavedBodiesReportTest {
    private val told = mutableListOf<Pair<String, String>>()

    /** Where the saved bodies were reported. */
    private val places = mutableListOf<CoroutineContext?>()

    private fun connections() =
        adaConnections(DOWNLOAD_SESSION) { request ->
            val email =
                if ("bodyValues" in request) {
                    """{"id":"e1","receivedAt":"2026-10-04T09:30:00Z","attachments":[],
                        "textBody":[{"partId":"1","type":"text/plain"}],"bodyValues":{"1":{"value":"Hi"}}}"""
                } else {
                    """{"id":"e1","textBody":[{"partId":"1","type":"text/plain","size":2}]}"""
                }
            """{"methodResponses":[["Email/get",{"state":"e","list":[$email]},"c0"]]}"""
        }

    private fun TestScope.bodies(cache: MailCache): JmapMessageBodies {
        val saving = CoroutineScope(UnconfinedTestDispatcher(testScheduler))
        return JmapMessageBodies(
            connections(),
            cache,
            saving = saving,
            savingAhead = EmptyCoroutineContext,
        ) { _, loginId, emails ->
            told += emails.map { loginId to it.id }
        }
    }

    /** As the app makes it, on the real scheduler. */
    private fun bodiesOfTheApp() =
        JmapMessageBodies(connections()) { _, loginId, emails ->
            places += currentCoroutineContext()[ContinuationInterceptor]
            told += emails.map { loginId to it.id }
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
    fun anOpenedBodyIsSavedBeforeOneFetchedAhead() =
        runTest {
            bodiesOfTheApp().content(OPENED_MESSAGE).toList()
            awaitReport()
            told.clear()
            bodiesOfTheApp().prefetch(listOf(OPENED_MESSAGE))
            awaitReport()

            val scheduler = CpuScheduler.shared
            assertEquals(
                listOf<CoroutineContext?>(scheduler.on(WorkPriority.High), scheduler.on(WorkPriority.Low)),
                places,
            )
        }

    @Test
    fun aBodyThatCouldNotBeSavedIsNotReported() =
        runTest {
            bodies(BrokenCache(writesFail = true)).content(OPENED_MESSAGE).toList()
            awaitReport()

            assertEquals(emptyList(), told)
        }
}
