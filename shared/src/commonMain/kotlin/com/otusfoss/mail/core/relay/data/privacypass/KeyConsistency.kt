package com.otusfoss.mail.core.relay.data.privacypass

import com.otusfoss.mail.core.relay.domain.RelayKeyProblem
import kotlin.time.Duration.Companion.days
import kotlin.time.Instant

/**
 * This record after reading [directory] at [now] (protocol, "Key consistency"). A directory with more
 * than three keys is refused, and so are keys that appear faster than monthly rotation allows: more
 * than [MAX_NEW_KEYS] first seen within [CHURN_WINDOW]. Either drops every pooled token. Otherwise
 * the tokens and mirror confirmations of keys the directory no longer lists are dropped, as those
 * keys retired, and new keys are remembered.
 */
internal fun RelayTokenRecord.withDirectory(
    directory: IssuerDirectory,
    now: Instant,
): RelayTokenRecord {
    val ids = directory.keys.map { it.key.idText }.toSet()
    val seconds = now.epochSeconds
    val remembered =
        (seen + (ids - seen.keys).associateWith { seconds })
            .filter { (id, first) -> id in ids || seconds - first < SEEN_KEPT.inWholeSeconds }
    val recent = remembered.values.count { seconds - it < CHURN_WINDOW.inWholeSeconds }
    return when {
        directory.tokenKeys.size > MAX_KEYS -> refused(RelayKeyProblem.TooManyKeys, now)
        recent > MAX_NEW_KEYS -> copy(seen = remembered).refused(RelayKeyProblem.TooManyKeys, now)
        else -> keeping(ids, remembered)
    }
}

/** This record with only the tokens and confirmations of the keys [ids], and the keys [remembered]. */
private fun RelayTokenRecord.keeping(
    ids: Set<String>,
    remembered: Map<String, Long>,
): RelayTokenRecord =
    copy(
        tokens = tokens.filterKeys { it in ids },
        seen = remembered,
        confirmed = confirmed intersect ids,
        problem = problem.takeIf { it == RelayKeyProblem.KeyNotInMirror },
    )

/**
 * This record after the relay's key mirror listed the keys [mirrored] (ids), or null when the relay
 * has none: the directory's keys [listed] are confirmed when the mirror names each of them;
 * otherwise the relay may be singling this device out, and every pooled token is dropped.
 */
internal fun RelayTokenRecord.withMirror(
    listed: Set<String>,
    mirrored: Set<String>?,
    now: Instant,
): RelayTokenRecord =
    if (mirrored == null || mirrored.containsAll(listed)) {
        copy(confirmed = confirmed + listed, problem = problem.takeIf { it == RelayKeyProblem.TooManyKeys })
    } else {
        refused(RelayKeyProblem.KeyNotInMirror, now)
    }

/** Whether a relay with [RelayKeyProblem.KeyNotInMirror] is due for another look at its mirror. */
internal fun RelayTokenRecord.mirrorRecheckDue(now: Instant): Boolean =
    problem != RelayKeyProblem.KeyNotInMirror || now.epochSeconds - checkedAt >= MIRROR_RECHECK.inWholeSeconds

/** Tokens of keys the mirror confirmed, which tunnels may spend; none while a problem lasts. */
internal val RelayTokenRecord.usableCount: Int
    get() = if (problem != null) 0 else tokens.filterKeys { it in confirmed }.values.sumOf { it.size }

internal val RelayTokenRecord.tokenCount: Int get() = tokens.values.sumOf { it.size }

private fun RelayTokenRecord.refused(
    reason: RelayKeyProblem,
    now: Instant,
): RelayTokenRecord = copy(tokens = emptyMap(), confirmed = emptySet(), problem = reason, checkedAt = now.epochSeconds)

/** The most keys a directory may list (protocol, "Keys"). */
private const val MAX_KEYS = 3

/** Three keys on first sight, then at most two new ones a month with 30-day rotation; one more for slack. */
private const val MAX_NEW_KEYS = 6
private val CHURN_WINDOW = 30.days
private val SEEN_KEPT = 90.days
private val MIRROR_RECHECK = 1.days
