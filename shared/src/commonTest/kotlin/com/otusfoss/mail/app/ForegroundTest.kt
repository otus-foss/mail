package com.otusfoss.mail.app

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.seconds

/** Background work waits for the first list, keeps out of the user's way, and stops off screen. */
@OptIn(ExperimentalCoroutinesApi::class)
class ForegroundTest {
    private val foreground = Foreground()
    private val shown = MutableStateFlow(true)
    private var started = 0
    private var ended = 0
    private var pass: suspend () -> Unit = {}

    private fun TestScope.follow() {
        backgroundScope.launch {
            foreground.whenQuiet(shown, 2.seconds) {
                started++
                pass()
                ended++
            }
        }
    }

    private fun TestScope.settle() {
        advanceTimeBy(3.seconds)
        runCurrent()
    }

    @Test
    fun nothingRunsBeforeTheFirstListHasLoaded() =
        runTest {
            follow()
            settle()
            assertEquals(0, started)
            val list = CompletableDeferred<Unit>()
            backgroundScope.launch { foreground.list { list.await() } }
            settle()
            assertEquals(0, started, "The list is still loading")

            list.complete(Unit)
            runCurrent()
            assertEquals(0, started, "The first rows have not settled")
            settle()

            assertEquals(1, ended)
        }

    @Test
    fun aListThatCouldNotLoadStartsNothing() =
        runTest {
            follow()

            runCatching { foreground.list { error("Offline") } }
            settle()

            assertEquals(0, started)
        }

    @Test
    fun itRunsOnceForEachListLoad() =
        runTest {
            follow()
            foreground.list {}
            settle()
            foreground.during {}
            shown.value = false
            runCurrent()
            shown.value = true
            settle()
            assertEquals(1, ended)

            foreground.list {}
            settle()

            assertEquals(2, ended)
        }

    @Test
    fun anOpenedMailStopsItAndItGoesOnAfterwards() =
        runTest {
            pass = { if (started == 1) awaitCancellation() }
            follow()
            foreground.list {}
            settle()
            val opened = CompletableDeferred<Unit>()

            backgroundScope.launch { foreground.during { opened.await() } }
            settle()
            assertEquals(1, started)
            opened.complete(Unit)
            settle()

            assertEquals(2, started)
            assertEquals(1, ended)
        }

    @Test
    fun itStopsWhenTheAppLeavesTheScreenAndGoesOnTheNextTime() =
        runTest {
            pass = { if (started == 1) awaitCancellation() }
            follow()
            foreground.list {}
            settle()

            shown.value = false
            settle()
            assertEquals(1, started)
            shown.value = true
            settle()

            assertEquals(2, started)
            assertEquals(1, ended)
        }

    @Test
    fun anOpenedMailCountsUntilItsContentEndsAndMayBeReadUntilTheNextList() =
        runTest {
            foreground.opened(emptyFlow<Unit>()).toList()

            assertEquals(0, foreground.activity.value.running)
            assertTrue(foreground.activity.value.mayBeReading)
            foreground.list {}
            assertFalse(foreground.activity.value.mayBeReading)
        }
}
