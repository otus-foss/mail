package com.otusfoss.mail.core.dates.data

import com.otusfoss.mail.testing.ADA_LOGIN
import io.ktor.http.Url
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Job
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals

/** One login's trouble leaves the others their turn. */
class DatesAheadTurnsTest {
    private val harness = AheadHarness(BOB)
    private val server = harness.server
    private val ada = Url(ADA_LOGIN.sessionUrl).host
    private val bob = Url(BOB.sessionUrl).host

    /** The host of each request, in the order they came in. */
    private val hosts = mutableListOf<String>()

    @Test
    fun aLoginThatCutThePassShortGoesAfterTheOthers() =
        runTest {
            server.add(aheadMail("m1"))
            val asked = CompletableDeferred<Unit>()
            var stalled = CompletableDeferred<Unit>()
            server.reaching = { host ->
                hosts += host
                if (host == ada) {
                    stalled.complete(Unit)
                    awaitCancellation()
                }
                asked.complete(Unit)
            }
            val ahead = harness.ahead()
            val first: Job = launch { ahead.pass() }
            stalled.await()
            first.cancelAndJoin()
            assertEquals(listOf(ada), hosts.distinct())

            hosts.clear()
            stalled = CompletableDeferred()
            val second = launch { ahead.pass() }
            stalled.await()

            assertEquals(listOf(bob, ada), hosts.distinct())
            assertEquals(setOf("m1"), harness.read("bob"))
            second.cancelAndJoin()
        }

    @Test
    fun aLoginThatFailedGoesAfterTheOthers() =
        runTest {
            server.reaching = { hosts += it }
            server.down += ada
            val ahead = harness.ahead()
            ahead.pass()
            assertEquals(listOf(ada, bob), hosts.distinct())

            hosts.clear()
            server.down.clear()
            ahead.pass()

            assertEquals(listOf(bob, ada), hosts.distinct())
        }

    @Test
    fun aStoreThatCannotBeWrittenLeavesEveryLoginForTheNextPass() =
        runTest {
            server.add(aheadMail("m1"))
            harness.disk.full = true
            val ahead = harness.ahead()

            ahead.pass()
            assertEquals(emptySet(), harness.read())

            harness.disk.full = false
            ahead.pass()
            assertEquals(setOf("m1"), harness.read())
            assertEquals(setOf("m1"), harness.read("bob"))
        }
}
