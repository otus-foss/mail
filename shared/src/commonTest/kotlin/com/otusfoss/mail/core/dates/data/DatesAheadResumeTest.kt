package com.otusfoss.mail.core.dates.data

import com.otusfoss.mail.core.cache.CacheKind
import com.otusfoss.mail.core.dates.domain.DATE_FINDER_VERSION
import com.otusfoss.mail.core.dates.domain.DateRecord
import com.otusfoss.mail.core.mail.putObject
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes

/** Reading ahead that stops and goes on: restarts, failures, forgotten states and two accounts. */
class DatesAheadResumeTest {
    private val harness = AheadHarness()
    private val server = harness.server

    private fun addOld(count: Int) = (1..count).forEach { server.add(aheadMail("m$it", ago = it.days)) }

    private fun AheadServer.dropAfter(bodyRequests: Int) {
        var seen = 0
        before = { calls ->
            if (calls.any { "fetchTextBodyValues" in it.arguments } && ++seen > bodyRequests) {
                throw kotlinx.io.IOException("Dropped")
            }
        }
    }

    @Test
    fun aRestartInTheMiddleOfTheFirstPassGoesOnWhereItStopped() =
        runTest {
            addOld(60)
            server.dropAfter(bodyRequests = 3)
            harness.ahead().pass()
            assertEquals(15, harness.read().size)
            server.before = {}

            harness.ahead().pass()

            assertEquals(60, harness.read().size)
            assertEquals(server.bodyAsks().distinct(), server.bodyAsks())
            assertEquals(
                emptyList(),
                harness.states
                    .read()
                    .getValue("ada")
                    .older,
            )
        }

    @Test
    fun aLostStateStartsAFirstPassAgainWithoutReadingARecordedMail() =
        runTest {
            addOld(3)
            harness.ahead().pass()
            harness.states.write(emptyMap())

            harness.ahead().pass()

            assertEquals(3, harness.read().size)
            assertEquals(3, server.bodyAsks().size)
        }

    @Test
    fun aNewFinderReadsTheFirstPassesMailAgain() =
        runTest {
            addOld(2)
            harness.ahead().pass()
            val older = DATE_FINDER_VERSION - 1
            harness.states.update { all -> all.mapValues { it.value.copy(finder = older) } }
            harness.stored.write("ada") {
                putObject(CacheKind.Dates, "m1", DateRecord.serializer(), DateRecord(older, 0))
            }
            harness.reach = AheadReach.NewMail
            harness.ahead().pass()
            assertEquals(2, server.bodyAsks().size)

            harness.reach = AheadReach.Everything
            harness.ahead().pass()
            harness.ahead().pass()

            assertEquals(listOf("m1", "m1", "m2"), server.bodyAsks().sorted())
            assertEquals(
                DATE_FINDER_VERSION,
                harness.stored
                    .records("ada")
                    .getValue("m1")
                    .version,
            )
        }

    @Test
    fun aForgottenStateReadsWhatCameSinceTheLastPass() =
        runTest {
            addOld(3)
            val ahead = harness.ahead()
            ahead.pass()
            server.add(aheadMail("new", ago = 0.minutes), aheadMail("newer", ago = 0.minutes, folder = "u"))
            server.forgotten = 5

            ahead.pass()

            assertEquals(setOf("m1", "m2", "m3", "new", "newer"), harness.read())
            assertEquals(server.bodyAsks().distinct(), server.bodyAsks())
        }

    @Test
    fun aLoginFarBehindReadsTheNewestMails() =
        runTest {
            val ahead = harness.ahead()
            ahead.pass()
            (1..MAX_AHEAD_MAILS + 4).forEach { server.add(aheadMail("m$it", ago = it.minutes)) }

            ahead.pass()

            assertEquals((1..MAX_AHEAD_MAILS).map { "m$it" }.toSet(), harness.read())
        }

    @Test
    fun whileNothingMayBeReadNoStateMovesOn() =
        runTest {
            val ahead = harness.ahead()
            ahead.pass()
            val stood = harness.states.read()
            server.add(aheadMail("new", ago = 0.minutes))
            harness.reach = AheadReach.Nothing
            val before = server.requests.size

            ahead.pass()

            assertEquals(before, server.requests.size)
            assertEquals(stood, harness.states.read())
            harness.reach = AheadReach.Everything
            ahead.pass()
            assertEquals(setOf("new"), harness.read())
        }

    @Test
    fun whatArrivedIsNotReadOnceTheSettingForbidsItMidway() =
        runTest {
            val ahead = harness.ahead()
            ahead.pass()
            (1..20).forEach { server.add(aheadMail("m$it", ago = it.minutes)) }
            server.before = { calls ->
                if (calls.any { "fetchTextBodyValues" in it.arguments }) harness.reach = AheadReach.Nothing
            }

            ahead.pass()

            assertEquals(emptySet(), harness.read())
            assertEquals(5, server.bodyAsks().size)
            assertEquals(
                20,
                harness.states
                    .read()
                    .getValue("ada")
                    .arrived.size,
            )
        }

    @Test
    fun theFirstPassWaitsForAFreeNetworkWhileNewMailDoesNot() =
        runTest {
            addOld(2)
            harness.reach = AheadReach.NewMail
            val ahead = harness.ahead()
            ahead.pass()
            server.add(aheadMail("new", ago = 0.minutes))
            ahead.pass()
            assertEquals(setOf("new"), harness.read())
            assertNull(
                harness.states
                    .read()
                    .getValue("ada")
                    .older,
            )

            harness.reach = AheadReach.Everything
            ahead.pass()

            assertEquals(setOf("m1", "m2", "new"), harness.read())
            assertEquals(server.bodyAsks().distinct(), server.bodyAsks())
        }

    @Test
    fun anAccountOutOfReachDoesNotHoldUpTheOther() =
        runTest {
            val two = AheadHarness(BOB)
            two.server.add(aheadMail("m1", ago = 1.hours))
            two.server.down += "away.example.org"
            val ahead = two.ahead()

            ahead.pass()
            assertEquals(setOf("m1"), two.read("ada"))
            assertEquals(emptySet(), two.read("bob"))

            two.server.down.clear()
            ahead.pass()

            assertEquals(setOf("m1"), two.read("bob"))
        }

    @Test
    fun aMailTheServerDeletedLeavesTheQueue() =
        runTest {
            addOld(3)
            server.before =
                { calls ->
                    if (calls.any { it.name == "Email/get" && "mailboxIds" in "${it.arguments}" }) server.delete("m2")
                }

            harness.ahead().pass()

            assertEquals(setOf("m1", "m3"), harness.read())
            assertEquals(
                emptyList(),
                harness.states
                    .read()
                    .getValue("ada")
                    .older,
            )
        }
}
