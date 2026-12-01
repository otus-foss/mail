package com.otusfoss.mail.core.remoteimages.data

import com.otusfoss.mail.core.remoteimages.domain.MessageKey
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals

class PrefetchChangesTest {
    @Test
    fun aForgottenStateStartsAgainFromNowWithoutOldMail() =
        runTest {
            val harness = queued(TestMail("m1"))
            harness.server.forgotState = true
            harness.server.deliver(TestMail("m2"))
            val before = harness.stateStore.read().getValue("ada")
            harness.prefetcher.run()
            assertEquals(setOf(MessageKey("ada", "m1")), harness.jobs.keys)
            assertNotEquals(before, harness.stateStore.read().getValue("ada"))
        }

    @Test
    fun everyPageOfChangesIsRead() =
        runTest {
            val harness = queued()
            harness.server.pageSize = 1
            harness.server.deliver(TestMail("m1"), TestMail("m2"), TestMail("m3"))
            harness.prefetcher.run()
            assertEquals(3, harness.jobs.size)
            assertEquals(4, harness.server.methods.count { it == "Email/changes" })
        }

    @Test
    fun aLoginTooFarBehindStartsAgainFromNow() =
        runTest {
            val harness = queued()
            harness.server.pageSize = 1
            harness.server.deliver(*(1..51).map { TestMail("m$it") }.toTypedArray())
            harness.prefetcher.run()
            assertEquals(emptyMap(), harness.jobs)
        }

    @Test
    fun bodiesAreReadAFewMessagesARequest() =
        runTest {
            val harness = queued()
            harness.server.deliver(*(1..5).map { TestMail("m$it") }.toTypedArray())
            harness.prefetcher.run()
            assertEquals(5, harness.jobs.size)
            assertEquals(2, harness.server.bodyRequests)
        }

    @Test
    fun spamSubfoldersAndUnknownMailboxesAreSkipped() =
        runTest {
            val harness = queued(TestMail("inbox"))
            harness.server.deliver(TestMail("sub", mailbox = "jj"), TestMail("unknown", mailbox = "zz"))
            harness.prefetcher.run()
            assertEquals(setOf(MessageKey("ada", "inbox")), harness.jobs.keys)
        }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun aSyncDuringARunIsNotLost() =
        runTest {
            val harness = queued(TestMail("m1"))
            harness.fetcher.during = {
                harness.server.deliver(TestMail("m2"))
                harness.prefetcher.syncFinished()
            }
            harness.runLater()
            advanceUntilIdle()
            assertEquals(setOf(MessageKey("ada", "m1"), MessageKey("ada", "m2")), harness.jobs.keys)
        }
}
