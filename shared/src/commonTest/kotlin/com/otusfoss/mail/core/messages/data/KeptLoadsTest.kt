package com.otusfoss.mail.core.messages.data

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Duration.Companion.minutes
import kotlin.time.TestTimeSource

@OptIn(ExperimentalCoroutinesApi::class)
class KeptLoadsTest {
    private val time = TestTimeSource()
    private var loads = 0
    private var answer = CompletableDeferred<String?>("one")

    private fun TestScope.kept() =
        KeptLoads<String, String>(5.minutes, time, backgroundScope) {
            loads++
            answer.await()
        }

    @Test
    fun anOldValueAnswersAtOnceWhileANewOneLoads() =
        runTest {
            val kept = kept()
            assertEquals("one", kept.of("ada"))
            assertEquals("one", kept.of("ada"))
            assertEquals(1, loads)
            time += 6.minutes
            answer = CompletableDeferred()
            assertEquals("one", kept.of("ada"), "The server has not answered yet")
            answer.complete("two")
            runCurrent()
            assertEquals("two", kept.of("ada"))
            assertEquals(2, loads)
        }

    @Test
    fun callersShareOneLoadThatOutlivesThem() =
        runTest {
            answer = CompletableDeferred()
            val kept = kept()
            val left = launch { kept.of("ada") }
            val waits = async { kept.of("ada") }
            runCurrent()
            left.cancel()
            answer.complete("one")
            assertEquals("one", waits.await())
            assertEquals(1, loads)
        }

    @Test
    fun aFailedLoadIsTriedAgain() =
        runTest {
            answer = CompletableDeferred(value = null)
            val kept = kept()
            assertEquals(null, kept.of("ada"))
            answer = CompletableDeferred("one")
            assertEquals("one", kept.of("ada"))
        }
}
