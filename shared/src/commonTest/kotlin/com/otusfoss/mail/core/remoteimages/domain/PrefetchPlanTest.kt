package com.otusfoss.mail.core.remoteimages.domain

import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant

class PrefetchPlanTest {
    private val now = Instant.parse("2026-11-01T10:00:00Z")
    private val urls =
        listOf(
            "https://a.example/1.png",
            "https://a.example/2.png",
            "https://a.example/3.png",
            "https://b.example/1.png",
            "https://user@C.example:443/1.png",
            "https://d.example/1.png",
        )

    @Test
    fun eachJobWaitsARandomJitterWithinItsBounds() {
        val dues = (0 until 200).map { seed -> newPrefetchJob("ada", "m$seed", urls, now, Random(seed)).due }
        assertTrue(dues.all { it >= now + PREFETCH_JITTER_MIN && it <= now + PREFETCH_JITTER_MAX })
        assertTrue(dues.distinct().size > 100, "jitter should spread messages apart")
    }

    @Test
    fun hostsComeInARandomOrderAndEachHostStaysTogether() {
        val orders = (0 until 20).map { seed -> shuffledByHost(urls, Random(seed)) }
        orders.forEach { order ->
            assertEquals(urls.toSet(), order.toSet())
            val hosts = order.map(::imageHost)
            assertEquals(hosts.distinct().size, hosts.zipWithNext().count { (a, b) -> a != b } + 1)
        }
        assertTrue(orders.map { order -> order.map(::imageHost).distinct() }.distinct().size > 1)
        assertNotEquals(urls, shuffledByHost(urls, Random(3)))
        assertEquals("c.example", imageHost("https://user@C.example:443/1.png"))
    }

    @Test
    fun aJobKeepsAtMostTheMessageImageLimit() {
        val many = (1..40).map { "https://a.example/$it.png" }
        assertEquals(MAX_MESSAGE_IMAGES, newPrefetchJob("ada", "m1", many, now, Random(1)).images.size)
    }

    @Test
    fun transientFailuresRetryAtMostTwiceThenFail() {
        val url = urls.first()
        val failed = mapOf(url to FetchFailure.Transient)
        val job = newPrefetchJob("ada", "m1", listOf(url), now, Random(1))
        val first = job.tried(failed, job.due)
        val second = first.tried(failed, first.due)
        val third = second.tried(failed, second.due)
        assertEquals(
            listOf(QueuedState.Waiting, QueuedState.Waiting, QueuedState.Failed),
            listOf(first, second, third).map { it.images.single().state },
        )
        assertEquals(MAX_RETRIES + 1, third.attempts)
        assertFalse(third.mayAttempt(third.due))
        assertEquals(
            QueuedState.Failed,
            third
                .copy(images = job.images)
                .givenUp()
                .images
                .single()
                .state,
        )
    }

    @Test
    fun anAttemptCountsBeforeAnythingIsFetched() {
        val job = newPrefetchJob("ada", "m1", urls.take(1), now, Random(1))
        val started = job.attempting(job.due, Random(2))
        assertEquals(1, started.attempts)
        assertTrue(started.due >= job.due + RETRY_BACKOFF)
        assertEquals(QueuedState.Waiting, started.images.single().state)
    }

    @Test
    fun anOverdueJobGetsANewDelayAndAWaitingOneKeepsItsTime() {
        val job = newPrefetchJob("ada", "m1", urls.take(1), now, Random(1))
        val later = job.due + 3.hours
        val moved = job.rejittered(later, Random(2))
        assertTrue(moved.due >= later + PREFETCH_JITTER_MIN && moved.due <= later + PREFETCH_JITTER_MAX)
        assertEquals(job, job.rejittered(now, Random(2)))
    }

    @Test
    fun logsNeverShowAddressesOrIds() {
        val job = newPrefetchJob("ada", "secret-mail", listOf("https://t.example/ada@example.org.png"), now, Random(1))
        assertFalse("example" in job.toString() || "secret" in job.toString(), job.toString())
        assertFalse("example" in job.images.single().toString())
    }

    @Test
    fun retriesWaitTheBackoffAndStayWithinADay() {
        val url = urls.first()
        val job = newPrefetchJob("ada", "m1", listOf(url), now, Random(1))
        val retried = job.tried(mapOf(url to FetchFailure.RelayUnavailable), job.due)
        assertTrue(retried.due >= job.due + RETRY_BACKOFF)
        val late = retried.tried(mapOf(url to FetchFailure.Transient), job.due + 23.hours + 50.minutes)
        assertEquals(QueuedState.Failed, late.images.single().state)
    }

    @Test
    fun aRefusedImageFailsAtOnceAndAFetchedOneIsCached() {
        val (refused, fetched, untried) = urls.take(3)
        val job = newPrefetchJob("ada", "m1", listOf(refused, fetched, untried), now, Random(1))
        val after = job.tried(mapOf(refused to FetchFailure.Refused, fetched to null), job.due)
        val states = after.images.associate { it.url to it.state }
        assertEquals(
            mapOf(refused to QueuedState.Failed, fetched to QueuedState.Cached, untried to QueuedState.Waiting),
            states,
        )
    }

    @Test
    fun theReaderSeesCachedQueuedFailedAndDroppedImages() {
        val job =
            PrefetchJob(
                "ada",
                "m1",
                listOf(
                    QueuedImage("w"),
                    QueuedImage("c", QueuedState.Cached),
                    QueuedImage("f", QueuedState.Failed),
                    QueuedImage("gone", QueuedState.Cached),
                ),
                discoveredAt = 0,
                dueAt = 0,
            )
        assertEquals(
            mapOf(
                "w" to ImageState.Queued,
                "c" to ImageState.Cached,
                "f" to ImageState.Failed,
                "gone" to ImageState.NotQueued,
            ),
            job.states { it == "c" },
        )
    }

    private fun PrefetchJob.tried(
        outcomes: Map<String, FetchFailure?>,
        at: Instant,
    ): PrefetchJob = attempting(at, Random(2)).afterAttempt(outcomes)
}
