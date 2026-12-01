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
 * fetches hosts in a random order ([shuffledByHost]). At most [MAX_MESSAGE_IMAGES] addresses count.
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
        images = shuffledByHost(urls.distinct().take(MAX_MESSAGE_IMAGES), random).map { QueuedImage(it) },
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
 * This job after a background attempt at [now] that gave [outcomes]: null for an image now cached,
 * else why it failed. A [FetchFailure.Refused] image fails at once. A transient or relay failure
 * waits for a later run, at most [MAX_RETRIES] times and only while that retry falls within
 * [RETRY_WINDOW] of the first attempt; then it fails. Retries wait [RETRY_BACKOFF] times the
 * attempts made, plus a random part of [PREFETCH_JITTER_MAX]. Images the attempt did not reach
 * keep waiting.
 */
fun PrefetchJob.afterAttempt(
    outcomes: Map<String, FetchFailure?>,
    now: Instant,
    random: Random,
): PrefetchJob {
    val attempt = attempts + 1
    val first = firstAttemptAt?.let(Instant::fromEpochMilliseconds) ?: now
    val retryAt = now + RETRY_BACKOFF * attempt + random.between(Duration.ZERO, PREFETCH_JITTER_MAX)
    val mayRetry = attempt <= MAX_RETRIES && retryAt <= first + RETRY_WINDOW
    return copy(
        images = images.map { image -> image.after(outcomes, mayRetry) },
        dueAt = retryAt.toEpochMilliseconds(),
        attempts = attempt,
        firstAttemptAt = first.toEpochMilliseconds(),
    )
}

private fun QueuedImage.after(
    outcomes: Map<String, FetchFailure?>,
    mayRetry: Boolean,
): QueuedImage {
    if (state != QueuedState.Waiting || url !in outcomes) return this
    val failure = outcomes[url]
    return when {
        failure == null -> copy(state = QueuedState.Cached)
        failure == FetchFailure.Refused || !mayRetry -> copy(state = QueuedState.Failed)
        else -> this
    }
}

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

/** Whether this job is older than [PREFETCH_RETENTION] at [now], so it goes. */
fun PrefetchJob.expired(now: Instant): Boolean = Instant.fromEpochMilliseconds(discoveredAt) + PREFETCH_RETENTION < now

/** A random duration from [from] up to [until]. */
private fun Random.between(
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
