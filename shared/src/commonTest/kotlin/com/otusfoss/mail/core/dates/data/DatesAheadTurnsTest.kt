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
import kotlin.test.assertNull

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
    fun aSlowLoginAndABusyOneTakeTurns() =
        runTest {
            (1..30).forEach { server.add(aheadMail("m$it")) }
            var stalled = CompletableDeferred<Unit>()
            var bodyAsks = 0

            suspend fun stall(): Nothing {
                stalled.complete(Unit)
                awaitCancellation()
            }
            server.reaching = { host -> if (host == ada) stall() }
            // Only Bob gets this far, and his server answers one batch in each pass.
            server.before = { calls -> if (calls.readsBodies() && bodyAsks++ > 0) stall() }
            val ahead = harness.ahead()

            repeat(6) {
                stalled = CompletableDeferred()
                bodyAsks = 0
                val pass = launch { ahead.pass() }
                stalled.await()
                pass.cancelAndJoin()
            }

            assertEquals(15, harness.read("bob").size)
        }

    @Test
    fun nothingMoreIsAskedOnceReadingAheadIsOff() =
        runTest {
            val ahead = harness.ahead()
            ahead.pass()
            // Three pages of changes.
            (1..250).forEach { server.add(aheadMail("m$it")) }
            server.reaching = { hosts += it }
            server.before = { calls ->
                if (calls.any { it.name == "Email/changes" }) harness.reach = AheadReach.Nothing
            }
            server.requests.clear()

            ahead.pass()

            assertEquals(listOf("Email/changes"), server.requests.flatten().map { it.name })
            // Bob leads the second pass, and Ada after him is left alone.
            assertEquals(listOf(bob), hosts.distinct(), "The next login is not asked")
        }

    @Test
    fun aListingOfManyPagesStopsOnceReadingAheadIsOff() =
        runTest {
            (1..5).forEach { server.add(aheadMail("m$it")) }
            server.queryCap = 2
            server.before = { calls ->
                if (calls.any { it.name == "Email/query" }) harness.reach = AheadReach.Nothing
            }

            harness.ahead().pass()

            assertEquals(1, server.requests.flatten().count { it.name == "Email/query" })
            assertNull(harness.place())
        }

    @Test
    fun aCacheThatCannotBeWrittenLeavesEveryLoginForTheNextPass() =
        runTest {
            server.add(aheadMail("m1"))
            harness.stored.writesFail = true
            val ahead = harness.ahead()

            ahead.pass()
            assertEquals(emptySet(), harness.read())

            harness.stored.writesFail = false
            ahead.pass()
            assertEquals(setOf("m1"), harness.read())
            assertEquals(setOf("m1"), harness.read("bob"))
        }
}
