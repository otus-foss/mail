package com.otusfoss.mail.core.dates.data

import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.minutes

/** A mail that breaks its request never holds up the mail around it. */
class DatesAheadHostileTest {
    private val harness = AheadHarness()
    private val server = harness.server

    private fun addMails() = (1..8).forEach { server.add(aheadMail("m$it", ago = it.days)) }

    private val rest = (1..8).filter { it != 3 }.map { "m$it" }.toSet()

    private suspend fun older() = harness.place()?.older

    /** Runs the passes a mail is given before it is passed over, checking that the others are read at once. */
    private suspend fun passedOverAfterThreePasses() {
        val ahead = harness.ahead()
        ahead.pass()
        assertEquals(rest, harness.read())
        harness.passWithNewMail(ahead)
        assertEquals(listOf("m3"), older())
        harness.passWithNewMail(ahead)
        assertEquals(emptyList(), older())
    }

    @Test
    fun aMailWhoseAnswerDoesNotReadIsPassedOver() =
        runTest {
            addMails()
            server.broken += "m3"

            passedOverAfterThreePasses()
        }

    @Test
    fun aMailTheServerFailsOnIsPassedOver() =
        runTest {
            addMails()
            server.failing += "m3"

            passedOverAfterThreePasses()
        }

    @Test
    fun mailThatNeverReadsIsGivenUpAfterAFewRuns() =
        runTest {
            val ahead = harness.ahead()
            ahead.pass()
            server.add(aheadMail("poison", ago = 1.minutes))
            server.broken += "poison"

            harness.passWithNewMail(ahead)
            harness.passWithNewMail(ahead)
            assertEquals(
                listOf("poison"),
                harness.place()?.arrived,
            )
            harness.passWithNewMail(ahead)

            assertEquals(
                emptyList(),
                harness.place()?.arrived,
            )
            server.add(aheadMail("after", ago = 0.minutes))
            ahead.pass()
            assertTrue("after" in harness.read())
        }

    /** The finder reads no heading in a line this long, so a list's mail with one is left alone. */
    @Test
    fun aHugeSubjectEndsTheReadingAllTheSame() =
        runTest {
            val subject = "invoice ".repeat(100_000)
            server.add(
                aheadMail("direct", subject = subject),
                aheadMail("listed", subject = subject).copy(listId = "news.example.org"),
            )

            harness.ahead().pass()

            assertEquals(setOf("direct"), harness.read())
            assertEquals(
                emptyList(),
                harness.place()?.older,
            )
        }
}
