package com.otusfoss.mail.core.dates.data

import com.otusfoss.mail.testing.MethodCall
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Duration
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.seconds

/** Passes the user cuts while a request is still waiting for its answer. */
class DatesAheadCutTest {
    private val harness = AheadHarness()
    private val server = harness.server
    private val ahead = harness.ahead()
    private val ids = (1..8).map { "m$it" }

    private fun addEight() = ids.forEachIndexed { index, id -> server.add(aheadMail(id, ago = (index + 1).days)) }

    /** A second a request, and no answer to one that reads the body of [silent]. */
    private fun answersAllBut(silent: String): (List<MethodCall>) -> Duration =
        { calls -> if (calls.readsBodies(silent)) 1.hours else 1.seconds }

    /** The body requests, by the mails each one asked for. */
    private fun bodyRequests() =
        server.requests
            .flatten()
            .filter { "fetchTextBodyValues" in it.arguments }
            .map { call -> ids.filter { listOf(call).readsBodies(it) } }

    @Test
    fun aMailThatNeverAnswersHoldsUpNoOtherWhenPassesAreShorterThanItsTimeout() =
        runTest {
            addEight()

            repeat(4) { harness.passFor(ahead, 20.seconds, answersAllBut("m3")) }

            assertEquals(ids.toSet() - "m3", harness.read())
        }

    @Test
    fun aPassCutSoonerSaysNothingAboutTheMailsAskedFor() =
        runTest {
            addEight()
            val asked = mutableListOf<Boolean>()
            val cost = answersAllBut("m3")

            repeat(2) {
                harness.passFor(ahead, 8.seconds) { calls ->
                    if (calls.readsBodies()) asked += calls.readsBodies("m1") && calls.readsBodies("m5")
                    cost(calls)
                }
            }

            assertEquals(listOf(true, true), asked, "The same five together, both times")
        }

    @Test
    fun noBodyIsAskedForTwiceWhereverTheAppIsStopped() =
        runTest {
            val whole =
                withManyMails()
                    .apply { ahead().pass() }
                    .server.requests.size

            for (answered in 0..whole) {
                val one = withManyMails()
                one.passFor(one.ahead(), answered.seconds) { 1.seconds }

                one.ahead().pass()

                assertEquals(MANY, one.read().size, "stopped after $answered requests")
                assertEquals(one.server.bodyAsks().distinct(), one.server.bodyAsks(), "after $answered requests")
            }
        }

    /** Mails for three rounds of envelopes, each with its bodies, the last one not full. */
    private fun withManyMails() =
        AheadHarness().apply { repeat(MANY) { server.add(aheadMail("m$it", ago = (it + 1).hours)) } }

    @Test
    fun aBodyReadAloneIsKeptThoughThePassIsCutRightAfter() =
        runTest {
            addEight()
            // The five together fail over m3, so each is asked alone, and m5 is never answered.
            server.status = { calls ->
                if (calls.readsBodies("m3")) HttpStatusCode.InternalServerError else HttpStatusCode.OK
            }

            harness.passFor(ahead, 20.seconds) { calls ->
                if (calls.readsBodies("m5") && !calls.readsBodies("m1")) 1.hours else 1.seconds
            }

            assertEquals(setOf("m1", "m2", "m4"), harness.read())
            server.status = { HttpStatusCode.OK }
            server.requests.clear()
            harness.passFor(ahead, 1.hours) { 1.seconds }
            assertEquals(ids.toSet(), harness.read())
            assertEquals(setOf("m3", "m5", "m6", "m7", "m8"), bodyRequests().flatten().toSet())
        }

    private companion object {
        const val MANY = 60
    }
}
