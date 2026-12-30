package com.otusfoss.mail.feature.inbox.presentation

import com.otusfoss.mail.core.messages.domain.MailScope
import com.otusfoss.mail.core.messages.domain.ReadStatus
import com.otusfoss.mail.core.messages.domain.ReceivedAt
import com.otusfoss.mail.feature.inbox.domain.InboxFilters
import com.otusfoss.mail.feature.inbox.domain.InboxSnapshot
import com.otusfoss.mail.feature.inbox.domain.InboxStorage
import com.otusfoss.mail.feature.inbox.domain.InboxStorageException
import com.otusfoss.mail.feature.inbox.domain.MailQuery
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

@OptIn(ExperimentalCoroutinesApi::class)
class InboxFeedCacheTest {
    @Test
    fun theDevicesCopyShowsWhileLoadingAndTheServersReplacesIt() =
        runTest {
            val source = GatedSource()
            val state = InboxFeedState(source, this)
            state.refresh()
            runCurrent()
            source.cachedReads.single().complete(snapshot("kept"))
            runCurrent()
            assertEquals(listOf("kept"), state.messages.map { it.id })
            assertTrue(state.loading, "The server has not answered yet")
            source.loads.single().complete(snapshot("new", "kept"))
            runCurrent()
            assertEquals(listOf("new", "kept"), state.messages.map { it.id })
            assertFalse(state.loading)
        }

    @Test
    fun aSlowDeviceReadNeverReplacesTheServersMail() =
        runTest {
            val source = GatedSource()
            val state = InboxFeedState(source, this)
            state.refresh()
            runCurrent()
            source.loads.single().complete(snapshot("new"))
            runCurrent()
            source.cachedReads.single().complete(snapshot("old"))
            runCurrent()
            assertEquals(listOf("new"), state.messages.map { it.id })
        }

    @Test
    fun aRefreshOfAShownListSkipsTheDevicesCopy() =
        runTest {
            val source = GatedSource()
            val state = InboxFeedState(source, this)
            state.refresh()
            runCurrent()
            source.cachedReads.single().complete(snapshot())
            source.loads.single().complete(snapshot("a"))
            runCurrent()
            state.refresh()
            runCurrent()
            assertEquals(1, source.cachedReads.size)
            assertEquals(listOf("a"), state.messages.map { it.id }, "The shown mail stays while the server answers")
            source.loads.last().complete(snapshot("a"))
            runCurrent()
        }

    @Test
    fun aNewScopeShowsItsOwnCopyAndNotTheOldScopesLateRead() =
        runTest {
            val source = GatedSource()
            val state = InboxFeedState(source, this)
            state.refresh()
            runCurrent()
            state.show(MailScope.Folders(setOf(MailScope.Folder("ada", "l"))))
            runCurrent()
            source.cachedReads[0].complete(snapshot("inbox"))
            source.cachedReads[1].complete(snapshot("later"))
            runCurrent()
            assertEquals(listOf("later"), state.messages.map { it.id })
            source.loads.forEach { it.complete(snapshot("later")) }
            runCurrent()
        }

    @Test
    fun aFailedCacheWriteKeepsTheListAndAsksForARefresh() =
        runTest {
            val source = GatedSource()
            val state = InboxFeedState(source, this)
            state.refresh()
            runCurrent()
            source.cachedReads.single().complete(snapshot("kept"))
            source.loads.single().completeExceptionally(
                InboxStorageException(IllegalStateException("disk full"), InboxStorage.Cache),
            )
            runCurrent()
            assertEquals(listOf("kept"), state.messages.map { it.id })
            assertEquals("Couldn't save cached mail. Refresh to try again.", state.notice)
            assertFalse(state.loading)
        }

    @Test
    fun aSlowLoadShowsWhatTheDeviceHasUntilTheServerAnswers() =
        gatedTest { source, state ->
            state.refresh()
            waitASecond()
            source.cachedReads.forEach { it.complete(snapshot()) }
            runCurrent()
            assertTrue(state.loading, "Nothing saved yet is not an empty list")
            source.loads.single().complete(snapshot("kept"))
            runCurrent()

            state.refresh()
            waitASecond()
            source.cachedReads.last().complete(snapshot("new", "kept"))
            runCurrent()
            assertEquals(listOf("new", "kept"), state.messages.map { it.id })
            assertTrue(state.loading, "A slow account has not answered")

            state.refresh()
            waitASecond()
            source.loads.last().complete(snapshot("server"))
            source.cachedReads.last().complete(snapshot("device"))
            runCurrent()
            assertEquals(listOf("server"), state.messages.map { it.id })
        }

    @Test
    fun onlyALoadStillRunningAfterASecondReadsTheDeviceAndKeepsThatWhenItFails() =
        gatedTest { source, state ->
            val failure = InboxStorageException(IllegalStateException("disk full"), InboxStorage.Cache)
            state.refresh()
            runCurrent()
            source.cachedReads.single().complete(snapshot())
            source.loads.single().complete(snapshot("kept"))
            runCurrent()
            state.refresh()
            runCurrent()
            source.loads.last().completeExceptionally(failure)
            advanceTimeBy(2.seconds)
            state.refresh()
            advanceTimeBy(600.milliseconds)
            state.refresh()
            advanceTimeBy(600.milliseconds)
            assertEquals(1, source.cachedReads.size, "A failed or replaced load leaves no read behind")

            waitASecond()
            source.cachedReads.last().complete(snapshot("new", "kept"))
            source.loads.last().completeExceptionally(failure)
            runCurrent()
            assertEquals(listOf("new", "kept"), state.messages.map { it.id })
            assertEquals("Couldn't save cached mail. Refresh to try again.", state.notice)
            assertFalse(state.loading)
        }

    @Test
    fun aSlowFilteredLoadKeepsTheRowsPastTheDevicesCopy() =
        gatedTest { source, state ->
            val older = feedMessage("older").copy(received = ReceivedAt("2026-09-01", "12:00"))
            state.query = MailQuery(filters = InboxFilters(status = ReadStatus.Unread))
            runCurrent()
            source.cachedReads.single().complete(snapshot())
            source.loads.single().complete(InboxSnapshot(listOf(feedMessage("a"), older), hasMore = true))
            runCurrent()
            state.refresh()
            waitASecond()
            source.cachedReads.last().complete(snapshot("a", hasMore = true))
            runCurrent()
            assertEquals(2, source.cachedReads.size)
            assertEquals(listOf("a", "older"), state.messages.map { it.id })
        }

    @Test
    fun aSlowLoadOfOneAccountDoesNotReadTheDevice() =
        gatedTest { source, state ->
            source.accounts = 1
            state.refresh()
            waitASecond()
            source.cachedReads.single().complete(snapshot())
            source.loads.single().complete(snapshot("kept"))
            runCurrent()
            state.refresh()
            waitASecond()
            assertEquals(1, source.cachedReads.size, "Its own rows are all on screen already")
        }

    @Test
    fun aLoadStillRunningReadsTheDeviceOnceMoreAfterTheFirstReadIsDone() =
        gatedTest { source, state ->
            state.refresh()
            runCurrent()
            source.cachedReads.single().complete(snapshot())
            source.loads.single().complete(snapshot("kept"))
            runCurrent()
            state.refresh()
            waitASecond()
            advanceTimeBy(10.seconds)
            assertEquals(2, source.cachedReads.size, "No read starts while one still runs")

            source.cachedReads.last().complete(snapshot("kept"))
            advanceTimeBy(5.seconds)
            source.cachedReads.last().complete(snapshot("new", "kept"))
            advanceTimeBy(20.seconds)
            assertEquals(3, source.cachedReads.size, "Two reads for a load")
            assertEquals(listOf("new", "kept"), state.messages.map { it.id })
        }

    /** Releases what the source still holds, so a failed assertion fails the test instead of hanging it. */
    private fun gatedTest(body: TestScope.(GatedSource, InboxFeedState) -> Unit) =
        runTest {
            val source = GatedSource()
            try {
                body(source, InboxFeedState(source, this))
            } finally {
                source.answerRest()
            }
        }

    private fun TestScope.waitASecond() {
        advanceTimeBy(1.seconds)
        runCurrent()
    }
}
