package com.otusfoss.mail.core.dates.data

import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals

/** How much new mail waits to be read, when it comes faster than it can be. */
class DatesAheadQueueTest {
    private val harness = AheadHarness()
    private val server = harness.server
    private val ahead = harness.ahead()
    private var arrived = 0

    /** Follows the server from an empty mailbox, which then lists changes and reads no mail. */
    private suspend fun followWithoutReading() {
        ahead.pass()
        server.status = { calls ->
            if (calls.any { it.name == "Email/get" }) HttpStatusCode.ServiceUnavailable else HttpStatusCode.OK
        }
    }

    private suspend fun arrive(count: Int) {
        repeat(count) { server.add(aheadMail("m${++arrived}")) }
        ahead.pass()
    }

    private suspend fun queued() =
        harness.states
            .read()
            .getValue("ada")
            .arrived

    @Test
    fun newMailPushesNoWaitingOneOut() =
        runTest {
            followWithoutReading()

            arrive(MAX_AHEAD_MAILS)
            arrive(40)

            assertEquals(MAX_AHEAD_MAILS + 40, queued().size)
        }

    @Test
    fun pastTheMostThatWaitTheOldestAreDropped() =
        runTest {
            followWithoutReading()

            repeat(5) { arrive(450) }

            val waiting = queued()
            assertEquals(MAX_QUEUED_MAILS, waiting.size)
            // The first batch of 450 lost its last 250.
            assertEquals((1..200).map { "m$it" }, waiting.takeLast(200))
        }
}
