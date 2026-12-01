package com.otusfoss.mail.core.remoteimages.domain

import kotlin.random.Random
import kotlin.time.Duration
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant

/**
 * A job for [urls] of a message found at [now]. It waits a random [PREFETCH_JITTER_MIN] to
 * [PREFETCH_JITTER_MAX], so a sender cannot tie the fetch to the moment the mail arrived, and it
 * fetches hosts in a random order ([shuffledByHost]). At most [MAX_MESSAGE_IMAGES] addresses count,
 * each at most [MAX_IMAGE_URL_CHARS] long, as the fetcher takes no longer one.
 */
fun newPrefetchJob(
    loginId: String,
    emailId: String,
    urls: List<String>,
    now: Instant,
    random: Random,
): PrefetchJob =
    PrefetchJob(
        loginId = loginId,
        emailId = emailId,
        images =
            shuffledByHost(
                urls.filter { it.length <= MAX_IMAGE_URL_CHARS }.distinct().take(MAX_MESSAGE_IMAGES),
                random,
            ).map { QueuedImage(it) },
        discoveredAt = now.toEpochMilliseconds(),
        dueAt = (now + random.between(PREFETCH_JITTER_MIN, PREFETCH_JITTER_MAX)).toEpochMilliseconds(),
    )

/**
 * [urls] grouped by host, with the groups and the addresses inside each in a random order, so
 * neither the first host contacted nor the order within one host follows the message.
 */
fun shuffledByHost(
    urls: List<String>,
    random: Random,
): List<String> =
    urls
        .groupBy(::imageHost)
        .values
        .map { it.shuffled(random) }
        .shuffled(random)
        .flatten()

/** The host of an image address, in lower case, without user, port, path, or query. */
fun imageHost(url: String): String =
    url
        .substringAfter("://")
        .substringBefore('/')
        .substringBefore('?')
        .substringBefore('#')
        .substringAfterLast('@')
        .substringBefore(':')
        .lowercase()

/**
 * This job after the user asked to load [outcomes] now. Images the user's fetch got are cached; a
 * refused one fails. A transient failure of an image a background run still waits for keeps it
 * waiting, so the user's tap never takes a retry away; any other failure fails.
 */
fun PrefetchJob.afterLoad(outcomes: Map<String, FetchFailure?>): PrefetchJob {
    val known = images.map { it.url }.toSet()
    val updated =
        images.map { image ->
            val failure = outcomes[image.url]
            when {
                image.url !in outcomes -> image
                failure == null -> image.copy(state = QueuedState.Cached)
                image.state == QueuedState.Waiting && failure != FetchFailure.Refused -> image
                else -> image.copy(state = QueuedState.Failed)
            }
        }
    val added =
        outcomes
            .filterKeys { it !in known }
            .map { (url, failure) -> QueuedImage(url, if (failure == null) QueuedState.Cached else QueuedState.Failed) }
    return copy(images = updated + added)
}

/**
 * These jobs, at most [max] of them: past that, finished jobs go first, oldest first, then the
 * oldest that still wait.
 */
fun Map<MessageKey, PrefetchJob>.retained(max: Int = MAX_PREFETCH_JOBS): Map<MessageKey, PrefetchJob> {
    if (size <= max) return this
    val dropped =
        values
            .sortedWith(compareBy<PrefetchJob> { it.waiting.isNotEmpty() }.thenBy { it.discoveredAt })
            .take(size - max)
            .map { it.key }
            .toSet()
    return filterKeys { it !in dropped }
}

/** Whether this job is older than [PREFETCH_RETENTION] at [now], so it goes. */
fun PrefetchJob.expired(now: Instant): Boolean = Instant.fromEpochMilliseconds(discoveredAt) + PREFETCH_RETENTION < now

/** A random duration from [from] up to [until]. */
internal fun Random.between(
    from: Duration,
    until: Duration,
): Duration = nextLong(from.inWholeMilliseconds, until.inWholeMilliseconds + 1).milliseconds

/** The shortest and longest wait between finding a message and fetching its images. */
val PREFETCH_JITTER_MIN: Duration = 1.minutes
val PREFETCH_JITTER_MAX: Duration = 15.minutes

/** How often a transient failure is tried again, how long apart at least, and within how long. */
const val MAX_RETRIES: Int = 2
val RETRY_BACKOFF: Duration = 30.minutes
val RETRY_WINDOW: Duration = 24.hours

/** How long a queued message is kept, fetched or not. */
val PREFETCH_RETENTION: Duration = 7.days

/** The most messages the queue keeps, so a flood of mail cannot grow its store without bound. */
const val MAX_PREFETCH_JOBS: Int = 1000

/** The longest image address queued, the same as the fetcher's own limit. */
const val MAX_IMAGE_URL_CHARS: Int = 4096
