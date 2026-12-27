package com.otusfoss.mail.core.remoteimages.data

import com.otusfoss.core.storage.InMemoryStringMapStore
import com.otusfoss.core.storage.StringMapStore
import com.otusfoss.mail.core.remoteimages.domain.MessageKey
import com.otusfoss.mail.core.remoteimages.domain.PREFETCH_RETENTION
import com.otusfoss.mail.core.remoteimages.domain.PrefetchJob
import com.otusfoss.mail.core.remoteimages.domain.PrefetchQueueStore
import com.otusfoss.mail.core.remoteimages.domain.PrefetchStateStore
import com.otusfoss.mail.core.remoteimages.domain.newPrefetchJob
import com.otusfoss.mail.core.remoteimages.domain.withCached
import com.otusfoss.mail.core.storage.DeviceStore
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import kotlin.coroutines.EmptyCoroutineContext
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.time.Duration.Companion.minutes

class PrefetchJobsTest {
    private val clock = TestClock()
    private val rows = JobRows()
    private val earlierValues = InMemoryStringMapStore()
    private val states = DeviceStore(InMemoryStringMapStore(), PrefetchStateStore)

    /** The queue as a new process builds it over what the last one kept. */
    private fun queue(earlier: StringMapStore = earlierValues) =
        PrefetchQueue(
            PrefetchJobs(rows, DeviceStore(earlier, PrefetchQueueStore), clock),
            states,
            { setOf("ada", "bob") },
            EmptyCoroutineContext,
        )

    private fun job(
        id: String,
        login: String = "ada",
    ) = newPrefetchJob(login, id, listOf("https://img.example/$id.png"), clock.now, Random(id.hashCode()))

    private fun finished(id: String) = job(id).withCached(setOf("https://img.example/$id.png"))

    private fun List<PrefetchJob>.byKey() = associateBy { it.key }

    private val later get() = clock.now + 16.minutes

    @Test
    fun aMessageWritesOnlyItsOwnRowHoweverManyJobsAreKept() =
        runTest {
            val queue = queue()
            queue.discovered("ada", "s1", List(KEPT) { finished("old$it") })
            rows.writes.clear()

            val new = job("new")
            queue.discovered("ada", "s2", listOf(new))
            queue.claim(new.key, later, Random(1))
            queue.update(new.key) { it.withCached(setOf("https://img.example/new.png")) }
            queue.updateAll { it }

            assertEquals(List(3) { setOf("ada\nnew") }, rows.writes)
            assertEquals(queue.jobs(), queue().jobs())
        }

    @Test
    fun aClaimIsSavedBeforeItReturns() =
        runTest {
            val queue = queue()
            val new = job("new")
            queue.discovered("ada", "s1", listOf(new))

            val claimed = queue.claim(new.key, later, Random(1))

            assertEquals(1, claimed?.attempts)
            assertEquals(claimed, rows.jobs[new.key])
        }

    @Test
    fun twoWorkersNeverClaimTheSameJob() =
        runTest {
            val queue = queue()
            val new = job("new")
            queue.discovered("ada", "s1", listOf(new))

            val claims = List(2) { async { queue.claim(new.key, later, Random(it)) } }.awaitAll()

            assertEquals(1, claims.count { it != null })
        }

    @Test
    fun theQueueOfAnEarlierReleaseMovesOnceWithItsDelays() =
        runTest {
            val before = listOf(job("a"), finished("b"), job("c", login = "bob")).byKey()
            DeviceStore(earlierValues, PrefetchQueueStore).write(before)

            assertEquals(before, queue().jobs())
            assertEquals(before, rows.jobs)
            assertEquals(emptyMap(), earlierValues.read())
            assertEquals(before, queue().jobs())
            assertEquals(1, rows.writes.size)
        }

    @Test
    fun aMoveCutShortStartsAgainAndKeepsTheNewerRows() =
        runTest {
            DeviceStore(earlierValues, PrefetchQueueStore).write(listOf(job("a"), job("b")).byKey())
            val stuck =
                object : StringMapStore by earlierValues {
                    override fun commit(values: Map<String, String>) = false
                }
            val claimed = queue(stuck).claim(MessageKey("ada", "a"), later, Random(1))

            val jobs = queue().jobs()

            assertEquals(claimed, jobs[MessageKey("ada", "a")])
            assertEquals(2, jobs.size)
            assertEquals(emptyMap(), earlierValues.read())
        }

    @Test
    fun aFullDeviceKeepsTheEarlierQueueUntilItsRowsAreSaved() =
        runTest {
            val before = listOf(job("a")).byKey()
            DeviceStore(earlierValues, PrefetchQueueStore).write(before)
            rows.full = true
            val queue = queue()

            assertEquals(before, queue.jobs())
            assertEquals(before, DeviceStore(earlierValues, PrefetchQueueStore).read())

            rows.full = false
            queue.discovered("ada", "s1", listOf(job("b")))
            assertEquals(before + listOf(job("b")).byKey(), rows.jobs)
            assertEquals(emptyMap(), earlierValues.read())
        }

    @Test
    fun whatAFullDeviceMissedIsSavedByTheNextChange() =
        runTest {
            val queue = queue()
            queue.discovered("ada", "s1", listOf(job("a"), job("b")))
            rows.full = true
            queue.discovered("ada", "s2", listOf(job("c")))
            queue.updateAll { job -> job.takeIf { it.emailId != "a" } }
            assertEquals(
                setOf("b", "c"),
                queue
                    .jobs()
                    .keys
                    .map { it.emailId }
                    .toSet(),
            )

            rows.full = false
            queue.discovered("ada", "s3", listOf(job("d")))

            assertEquals(
                setOf("b", "c", "d"),
                rows.jobs.keys
                    .map { it.emailId }
                    .toSet(),
            )
            assertEquals(queue.jobs(), rows.jobs)
        }

    @Test
    fun aDatabaseThatCannotBeReadLeavesTheQueueInMemoryUntilItCan() =
        runTest {
            queue().discovered("ada", "s1", listOf(job("a")))
            rows.broken = true
            val queue = queue()
            queue.discovered("ada", "s2", listOf(job("b")))
            assertEquals(
                setOf("b"),
                queue
                    .jobs()
                    .keys
                    .map { it.emailId }
                    .toSet(),
            )

            rows.broken = false

            assertEquals(
                setOf("a", "b"),
                queue
                    .jobs()
                    .keys
                    .map { it.emailId }
                    .toSet(),
            )
            assertEquals(queue.jobs(), rows.jobs)
        }

    @Test
    fun aRemovedAccountLeavesNoRowAfterACancelledWrite() =
        runTest {
            val queue = queue()
            queue.jobs()
            val discovery =
                launch(start = CoroutineStart.UNDISPATCHED) {
                    queue.discovered("ada", "s1", listOf(job("a"), job("b", login = "bob")))
                }
            discovery.cancel()
            discovery.join()
            assertEquals(2, rows.jobs.size)

            queue.forget("ada")

            assertEquals(setOf(MessageKey("bob", "b")), rows.jobs.keys)
            assertEquals(setOf(MessageKey("bob", "b")), queue().jobs().keys)
        }

    @Test
    fun rowsThatNoLongerOpenGoAfterTheRetention() =
        runTest {
            queue().discovered("ada", "s1", listOf(job("a")))
            rows.loseKey()
            assertNull(queue().jobs()[MessageKey("ada", "a")])
            assertEquals(1, rows.size)

            clock.now += PREFETCH_RETENTION + 1.minutes
            queue().jobs()

            assertEquals(0, rows.size)
        }

    @Test
    fun aMissingDatabaseIsOnlyCreatedForAJob() =
        runTest {
            val queue = queue()
            queue.jobs()
            queue.discovered("ada", "s1", emptyList())
            queue.forget("ada")
            queue.clear()
            assertEquals(0, rows.opens)

            queue.discovered("ada", "s2", listOf(job("a")))

            assertEquals(1, rows.jobs.size)
        }

    @Test
    fun clearingDropsRowsAndAnEarlierQueueWithoutOpeningAnything() =
        runTest {
            queue().discovered("ada", "s1", listOf(job("a")))
            rows.loseKey()
            DeviceStore(earlierValues, PrefetchQueueStore).write(listOf(job("b")).byKey())
            val opens = rows.opens
            val queue = queue()

            queue.clear()

            assertEquals(opens, rows.opens)
            assertFalse(rows.exists)
            assertEquals(emptyMap(), earlierValues.read())
            assertEquals(emptyMap(), queue.jobs())
            assertEquals(1, queue.version.value)

            queue.discovered("ada", "s2", listOf(job("c")))
            assertEquals(queue.jobs(), rows.jobs)
        }

    private companion object {
        const val KEPT = 700
    }
}
