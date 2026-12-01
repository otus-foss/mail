package com.otusfoss.mail.core.remoteimages.domain

import kotlin.random.Random
import kotlin.time.Duration
import kotlin.time.Instant

/**
 * Whether a background attempt may start at [now]: fewer than [MAX_RETRIES] retries were made, and
 * [now] is within [RETRY_WINDOW] of the first attempt.
 */
fun PrefetchJob.mayAttempt(now: Instant): Boolean {
    val first = firstAttemptAt?.let(Instant::fromEpochMilliseconds) ?: return true
    return attempts <= MAX_RETRIES && now <= first + RETRY_WINDOW
}

/**
 * This job as an attempt starts at [now], counted before anything is fetched, so an attempt that is
 * cut short, such as by the end of an iOS background task, still counts. The next attempt is due
 * [RETRY_BACKOFF] times the attempts made later, plus a random part of [PREFETCH_JITTER_MAX].
 */
fun PrefetchJob.attempting(
    now: Instant,
    random: Random,
): PrefetchJob {
    val attempt = attempts + 1
    val retryAt = now + RETRY_BACKOFF * attempt + random.between(Duration.ZERO, PREFETCH_JITTER_MAX)
    return copy(
        dueAt = retryAt.toEpochMilliseconds(),
        attempts = attempt,
        firstAttemptAt = firstAttemptAt ?: now.toEpochMilliseconds(),
    )
}

/**
 * This job after the attempt [attempting] counted gave [outcomes]: null for an image now cached,
 * else why it failed. A [FetchFailure.Refused] image fails at once. A transient or relay failure
 * waits for the next attempt while one is left, at most [MAX_RETRIES] and within [RETRY_WINDOW] of
 * the first; then it fails, and so does every image the attempt did not reach. While attempts are
 * left, those wait for the next.
 */
fun PrefetchJob.afterAttempt(outcomes: Map<String, FetchFailure?>): PrefetchJob {
    val mayRetry = mayAttempt(due)
    val after = copy(images = images.map { image -> image.after(outcomes, mayRetry) })
    val failure = outcomes.values.firstOrNull { it != null && it != FetchFailure.Refused }
    return after.copy(lastFailure = failure?.takeIf { after.waiting.isNotEmpty() })
}

/** This job with every waiting image failed, as no attempt is left. */
fun PrefetchJob.givenUp(): PrefetchJob =
    copy(images = images.map { if (it.state == QueuedState.Waiting) it.copy(state = QueuedState.Failed) else it })

/** This job with the images [cached] already holds marked cached, without fetching them. */
fun PrefetchJob.withCached(cached: Set<String>): PrefetchJob =
    copy(images = images.map { if (it.url in cached) it.copy(state = QueuedState.Cached) else it })

/**
 * This job due again a random [PREFETCH_JITTER_MIN] to [PREFETCH_JITTER_MAX] after [now] when it is
 * overdue, so a foreground sync that finds it never fetches it at once.
 */
fun PrefetchJob.rejittered(
    now: Instant,
    random: Random,
): PrefetchJob =
    if (isDue(
            now,
        )
    ) {
        copy(
            dueAt = (now + random.between(PREFETCH_JITTER_MIN, PREFETCH_JITTER_MAX)).toEpochMilliseconds(),
        )
    } else {
        this
    }

private fun QueuedImage.after(
    outcomes: Map<String, FetchFailure?>,
    mayRetry: Boolean,
): QueuedImage {
    val failure = outcomes[url]
    return when {
        state != QueuedState.Waiting -> this
        url in outcomes && failure == null -> copy(state = QueuedState.Cached)
        failure == FetchFailure.Refused || !mayRetry -> copy(state = QueuedState.Failed)
        else -> this
    }
}
