package com.otusfoss.mail.core.dates.data

import com.otusfoss.mail.core.messages.data.EMAIL_STATE
import com.otusfoss.mail.testing.MethodCall
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.minutes

/** What a pass costs, as docs/network.md states it. Every mail here has 4,000 bytes of text. */
class AheadCostTest {
    private val harness = AheadHarness()
    private val server = harness.server
    private val ahead = harness.ahead()
    private val text = "$BILL\n" + "Thank you for shopping with us. ".repeat(125)

    /** The requests and bytes of one pass. */
    private suspend fun cost(): Pair<Int, Long> {
        val requests = server.requests.size
        val bytes = server.bytes
        ahead.pass()
        return server.requests.size - requests to server.bytes - bytes
    }

    /** The cost of [count] mails that arrived after a pass had caught up and a list had loaded. */
    private suspend fun costOfNew(
        count: Int,
        most: Long,
    ): Int {
        server.add(aheadMail("first"))
        ahead.pass()
        (1..count).forEach { server.add(aheadMail("m$it", ago = 1.minutes, text = text)) }
        // The list load that found the new mail saved the state it saw.
        harness.stored.write("ada") { putValue(EMAIL_STATE, "e${count + 1}") }
        val (requests, bytes) = cost()
        println("$count new mails: $requests requests, $bytes bytes")
        assertEquals(count + 1, harness.read().size)
        assertTrue(bytes <= most, "$bytes bytes are more than $most")
        return requests
    }

    @Test
    fun nothingNewCostsNothingOnceAListLoaded() =
        runTest {
            assertEquals(0, costOfNew(0, most = 0))
        }

    @Test
    fun nothingNewCostsOneSmallRequestWithoutAList() =
        runTest {
            server.add(aheadMail("first"))
            ahead.pass()

            val (requests, bytes) = cost()

            println("0 new mails without a list: $requests requests, $bytes bytes")
            assertEquals(1, requests)
            assertTrue(bytes < 500, "$bytes bytes")
        }

    @Test
    fun tenNewMails() =
        runTest {
            // Email/changes, the envelopes, and two requests of five bodies.
            assertEquals(4, costOfNew(10, most = 60_000))
        }

    @Test
    fun fiveHundredNewMails() =
        runTest {
            // Five pages of changes, the envelopes of 25 mails a request, and 100 requests of bodies.
            assertEquals(125, costOfNew(500, most = 2_800_000))
        }

    @Test
    fun aServerThatFailsForEveryBodyCostsAtMostElevenRequestsAPass() =
        runTest {
            (1..200).forEach { server.add(aheadMail("m$it", ago = it.minutes, text = text)) }
            var asked = 0
            server.status = { calls ->
                asked++
                if (calls.readsBodies()) HttpStatusCode.InternalServerError else HttpStatusCode.OK
            }

            repeat(60) { pass ->
                val before = asked
                ahead.pass()
                assertTrue(asked - before <= 11, "pass $pass took ${asked - before} requests")
            }
        }

    /** The requests of the pass that recovers after 20 passes in which [fails] got 503, for 200 mails. */
    private suspend fun recovery(fails: (List<MethodCall>) -> Boolean): Int {
        val outage = AheadHarness()
        (1..200).forEach { outage.server.add(aheadMail("m$it", ago = it.minutes, text = text)) }
        val ahead = outage.ahead()
        outage.server.status = { calls -> if (fails(calls)) HttpStatusCode.ServiceUnavailable else HttpStatusCode.OK }
        repeat(20) { ahead.pass() }
        outage.server.status = { HttpStatusCode.OK }
        outage.server.requests.clear()

        ahead.pass()

        assertEquals(200, outage.read().size)
        println("recovery after an outage: ${outage.server.requests.size} requests")
        return outage.server.requests.size
    }

    /** The first pass over 200 mails takes 50 requests: the folders, the listing, 8 of envelopes, 40 of bodies. */
    @Test
    fun recoveringFromAServerThatFailedForBodiesCostsLittleMoreThanAFirstPass() =
        runTest {
            val inDoubt = mutableSetOf<String>()

            val requests =
                recovery { calls ->
                    inDoubt += (1..200).map { "m$it" }.filter { calls.readsBodies(it) }
                    calls.readsBodies()
                }

            assertEquals(100, inDoubt.size)
            assertTrue(requests <= 2 * 50 + inDoubt.size, "$requests requests")
        }

    @Test
    fun recoveringFromAServerThatFailedForEnvelopesCostsLittleMoreThanAFirstPass() =
        runTest {
            // Every mail's envelope was asked for in vain, so all 200 are in doubt.
            val requests = recovery { calls -> calls.any { "subject" in "${it.arguments}" } }

            assertTrue(requests <= 2 * 50 + 200, "$requests requests")
        }

    @Test
    fun theFirstPassOverFiveHundredMails() =
        runTest {
            (1..MAX_AHEAD_MAILS).forEach { server.add(aheadMail("m$it", ago = it.minutes, text = text)) }

            val (requests, bytes) = cost()

            println("first pass: $requests requests, $bytes bytes")
            // The folders, the listing, 20 requests of envelopes and 100 of bodies.
            assertEquals(122, requests)
            assertTrue(bytes <= 2_800_000, "$bytes bytes")
        }
}
