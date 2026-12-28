package com.otusfoss.mail.core.dates.data

import com.otusfoss.mail.core.cache.CacheKind
import com.otusfoss.mail.core.mail.EmailAddress
import com.otusfoss.mail.core.messages.data.EMAIL_STATE
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.minutes

/** Which mail is read ahead: in which folders, from whom, how old, how large and how often. */
class DatesAheadTest {
    private val harness = AheadHarness()
    private val server = harness.server
    private val ahead = harness.ahead()

    @Test
    fun theFirstPassReadsEveryFolderThatCounts() =
        runTest {
            server.add(
                aheadMail("inbox"),
                aheadMail("own", folder = "u"),
                aheadMail("spam", folder = "j"),
                aheadMail("trash", folder = "t"),
                aheadMail("sent", folder = "s"),
            )

            ahead.pass()

            assertEquals(setOf("inbox", "own"), harness.read())
            assertEquals(listOf("inbox", "own"), server.envelopeAsks().sorted())
        }

    @Test
    fun newMailIsReadWhereverItCounts() =
        runTest {
            ahead.pass()
            server.add(
                aheadMail("own", ago = 0.minutes, folder = "u"),
                aheadMail("spam", ago = 0.minutes, folder = "j"),
                aheadMail("trash", ago = 0.minutes, folder = "t"),
                aheadMail("sent", ago = 0.minutes, folder = "s"),
            )

            ahead.pass()

            assertEquals(setOf("own"), harness.read())
            assertEquals(listOf("own"), server.bodyAsks())
        }

    @Test
    fun onlyMailThatCanHoldADateHasItsBodyRead() =
        runTest {
            val unverified = aheadMail("unverified")
            server.add(
                aheadMail("bill"),
                unverified.copy(authenticationResults = listOf("mx.example.org; dmarc=fail")),
                aheadMail("news", subject = "Weekly picks").copy(listId = "news.example.org"),
                aheadMail("listed", subject = "Your invoice for December").copy(listId = "news.example.org"),
                aheadMail("ticket", subject = "Ihre Konzerttickets").copy(listId = "news.example.org"),
                aheadMail("forward", subject = "Fwd: Your invoice"),
                aheadMail("huge", size = 256_001),
                aheadMail("empty", size = 0),
                aheadMail("old", ago = 181.days),
                aheadMail("nobody").copy(from = listOf(EmailAddress(email = "not an address"))),
            )

            ahead.pass()

            assertEquals(listOf("bill", "listed", "ticket"), server.bodyAsks().sorted())
            assertEquals(setOf("bill", "listed", "ticket"), harness.read())
        }

    @Test
    fun onAFreeNetworkAMailIsNeverAskedForTwice() =
        runTest {
            (1..60).forEach { server.add(aheadMail("m$it", ago = it.days)) }
            server.add(aheadMail("news", subject = "Weekly picks").copy(listId = "news.example.org"))

            ahead.pass()
            ahead.pass()
            server.add(aheadMail("new", ago = 0.minutes))
            ahead.pass()
            harness.ahead().pass()

            assertEquals(61, harness.read().size)
            assertEquals(server.envelopeAsks().distinct(), server.envelopeAsks())
            assertEquals(server.bodyAsks().distinct(), server.bodyAsks())
        }

    @Test
    fun theFirstPassReadsTheNewestMailsOnly() =
        runTest {
            (1..MAX_AHEAD_MAILS + 3).forEach { server.add(aheadMail("m$it", ago = it.minutes)) }
            server.queryCap = 200

            ahead.pass()

            assertEquals((1..MAX_AHEAD_MAILS).map { "m$it" }.toSet(), harness.read())
        }

    @Test
    fun theBodiesAreNotKept() =
        runTest {
            server.add(aheadMail("m1"))

            ahead.pass()

            assertEquals(setOf("m1"), harness.read())
            assertEquals(emptySet(), harness.stored.ids("ada", CacheKind.Body))
            assertEquals(emptySet(), harness.stored.ids("ada", CacheKind.Email))
        }

    @Test
    fun aBodyOnTheDeviceIsReadFromThere() =
        runTest {
            server.add(aheadMail("saved"), aheadMail("away"))
            harness.stored.saveBodies(aheadMail("saved"))

            ahead.pass()

            assertEquals(setOf("saved", "away"), harness.read())
            assertEquals(listOf("away"), server.envelopeAsks())
        }

    @Test
    fun aSyncWithoutNewMailCostsNothingOnceAListLoaded() =
        runTest {
            server.add(aheadMail("m1"))
            ahead.pass()
            harness.stored.write("ada") { putValue(EMAIL_STATE, "e1") }
            val before = server.requests.size

            ahead.pass()

            assertEquals(before, server.requests.size)
        }

    @Test
    fun aSyncWithoutNewMailCostsOneSmallRequestWithoutAList() =
        runTest {
            server.add(aheadMail("m1"))
            ahead.pass()
            val before = server.requests.size

            ahead.pass()

            val asked = server.requests.drop(before).map { request -> request.map { it.name } }
            assertEquals(listOf(listOf("Email/changes")), asked)
            assertTrue(server.bytes > 0)
        }

    @Test
    fun theFirstListingStopsOnceTheNetworkIsNoLongerFree() =
        runTest {
            (1..5).forEach { server.add(aheadMail("m$it", ago = it.days)) }
            server.queryCap = 2
            server.before = { calls ->
                if (calls.any { it.name == "Email/query" }) harness.reach = AheadReach.NewMail
            }

            harness.ahead().pass()

            assertEquals(1, server.requests.flatten().count { it.name == "Email/query" })
        }
}
