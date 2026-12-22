package com.otusfoss.mail.core.dates.data

import com.otusfoss.mail.core.messages.data.EMAIL_STATE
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
