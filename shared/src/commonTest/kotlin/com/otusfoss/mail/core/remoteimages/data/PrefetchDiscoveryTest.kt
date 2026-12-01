package com.otusfoss.mail.core.remoteimages.data

import com.otusfoss.mail.core.mail.EmailAddressKey
import com.otusfoss.mail.core.messages.domain.RemoteImages
import com.otusfoss.mail.core.remoteimages.domain.MessageKey
import com.otusfoss.mail.core.remoteimages.domain.PREFETCH_JITTER_MAX
import com.otusfoss.mail.core.remoteimages.domain.PREFETCH_JITTER_MIN
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class PrefetchDiscoveryTest {
    @Test
    fun theFirstRunRecordsTheRouteAndStartsFromNow() =
        runTest {
            val server = PrefetchServer()
            server.deliver(TestMail("old"))
            val harness = PrefetchHarness(server, backgroundScope)
            harness.start()
            assertEquals(listOf("Email/get"), server.methods)
            assertEquals(mapOf("ada" to "e1"), harness.stateStore.read())
            assertEquals(RELAY_ON.toEpochMilliseconds(), harness.facts.read().relaySince)
            assertEquals(emptyMap(), harness.jobs)
        }

    @Test
    fun readAndUnreadMailAreQueuedAlike() =
        runTest {
            val harness = started()
            harness.server.deliver(TestMail("unread"), TestMail("read", read = true))
            harness.prefetcher.run()
            assertEquals(setOf(key("unread"), key("read")), harness.jobs.keys)
            assertEquals(listOf("https://img.example.com/read.png"), harness.jobs.getValue(key("read")).waiting)
            assertEquals(listOf("https://img.example.com/unread.png"), harness.jobs.getValue(key("unread")).waiting)
            assertEquals(mapOf("ada" to "e2"), harness.stateStore.read())
        }

    @Test
    fun spamAndTrashAreSkipped() =
        runTest {
            val harness = started()
            harness.server.deliver(TestMail("inbox"), TestMail("spam", mailbox = "j"), TestMail("trash", mailbox = "t"))
            harness.prefetcher.run()
            assertEquals(setOf(key("inbox")), harness.jobs.keys)
        }

    @Test
    fun mailReceivedBeforeTheRouteWentOnIsNotBackfilled() =
        runTest {
            val harness = started()
            harness.server.deliver(TestMail("before", received = "2026-11-01T09:59:59Z"), TestMail("after"))
            harness.prefetcher.run()
            assertEquals(setOf(key("after")), harness.jobs.keys)
        }

    @Test
    fun theNeverRuleQueuesNothing() =
        runTest {
            val harness = started()
            harness.behavior = harness.behavior.copy(remoteImages = RemoteImages.Never)
            harness.server.deliver(TestMail("m1", verified = true))
            harness.prefetcher.run()
            assertEquals(emptyMap(), harness.jobs)
            assertEquals(mapOf("ada" to "e2"), harness.stateStore.read())
        }

    @Test
    fun theKnownRuleQueuesOnlyAVerifiedKnownSender() =
        runTest {
            val harness = started()
            harness.behavior = harness.behavior.copy(remoteImages = RemoteImages.Known)
            harness.known = setOf(EmailAddressKey("grace@shop.example"), EmailAddressKey("news@shop.example"))
            harness.server.deliver(
                TestMail("claimed", sender = "news@shop.example"),
                TestMail("confirmed", sender = "grace@shop.example", verified = true),
                TestMail("stranger", sender = "ads@other.example", verified = true),
            )
            harness.prefetcher.run()
            assertEquals(setOf(key("confirmed")), harness.jobs.keys)
        }

    @Test
    fun unreadableKnownPeopleKeepTheStateForTheNextRun() =
        runTest {
            val harness = started()
            harness.behavior = harness.behavior.copy(remoteImages = RemoteImages.Known)
            harness.known = null
            harness.server.deliver(TestMail("m1", sender = "grace@shop.example", verified = true))
            harness.prefetcher.run()
            assertEquals(emptyMap(), harness.jobs)
            assertEquals(mapOf("ada" to "e1"), harness.stateStore.read())
        }

    @Test
    fun aNewJobWaitsItsJitterAndFetchesNothingYet() =
        runTest {
            val harness = started()
            harness.server.deliver(TestMail("m1"))
            val next = harness.prefetcher.run()
            val due = harness.jobs.getValue(key("m1")).due
            assertTrue(due >= RELAY_ON + PREFETCH_JITTER_MIN && due <= RELAY_ON + PREFETCH_JITTER_MAX, "$due")
            assertEquals(due, next)
            assertEquals(due, harness.woken.last())
            assertEquals(emptyList(), harness.fetcher.calls)
        }

    @Test
    fun aRemovalDuringDiscoveryWritesNothing() =
        runTest {
            val harness = started()
            harness.server.deliver(TestMail("m1"))
            harness.server.during = { harness.logins.remove("ada") }
            harness.prefetcher.run()
            assertEquals(emptyMap(), harness.jobs)
            assertEquals(mapOf("ada" to "e1"), harness.stateStore.read())
        }

    private suspend fun TestScope.started(): PrefetchHarness =
        PrefetchHarness(PrefetchServer(), backgroundScope).also { it.start() }

    private fun key(emailId: String) = MessageKey("ada", emailId)
}
