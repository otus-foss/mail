package com.otusfoss.mail.core.relay.data.privacypass

import com.otusfoss.mail.core.relay.domain.RelayKeyProblem
import kotlin.time.Duration.Companion.days
import kotlin.time.Instant

/**
 * This record after reading [directory] at [now] (protocol, "Key consistency"). A directory with more
 * than three keys is refused, and so are keys that appear faster than monthly rotation allows: more
 * than [MAX_NEW_KEYS] first seen within [CHURN_WINDOW]. Either drops every pooled token. Otherwise
 * the tokens of keys the directory no longer lists are dropped, as those keys retired, and new keys
 * are remembered.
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
        directory.tokenKeys.size > MAX_KEYS -> refused(now).copy(directoryProblem = RelayKeyProblem.TooManyKeys)
        recent > MAX_NEW_KEYS -> refused(now).copy(seen = remembered, directoryProblem = RelayKeyProblem.TooManyKeys)
        else -> keeping(ids, remembered)
    }
}

/** This record with only the tokens of the keys [ids], and the keys [remembered]. */
private fun RelayTokenRecord.keeping(
    ids: Set<String>,
    remembered: Map<String, Long>,
): RelayTokenRecord =
    copy(
        tokens = tokens.filterKeys { it in ids },
        seen = remembered,
        confirmed = confirmed.filterKeys { it in ids || it in mirrorKeys },
        directoryProblem = null,
    )

/**
 * Whether tunnels may spend tokens of the key [id] at [now]: a relay without a mirror confirms its
 * directory's keys itself; with one, a key counts for [CONFIRMATION] after a mirror fetch listed it;
 * before the app knows which, no key counts.
 */
internal fun RelayTokenRecord.isConfirmed(
    id: String,
    now: Instant,
): Boolean {
    val confirmedAt = confirmed[id] ?: return false
    return when (hasMirror) {
        false -> true
        true -> now.epochSeconds - confirmedAt < CONFIRMATION.inWholeSeconds
        null -> false
    }
}

/** Tokens tunnels may spend at [now]; none while a problem lasts. */
internal fun RelayTokenRecord.usableCount(now: Instant): Int =
    if (problem != null) 0 else tokens.filterKeys { isConfirmed(it, now) }.values.sumOf { it.size }

internal val RelayTokenRecord.tokenCount: Int get() = tokens.values.sumOf { it.size }

/** This record without any token or confirmation, as of [now]. */
internal fun RelayTokenRecord.refused(now: Instant): RelayTokenRecord =
    copy(tokens = emptyMap(), confirmed = emptyMap(), checkedAt = now.epochSeconds)

/** The most keys a directory or mirror may list (protocol, "Keys"). */
internal const val MAX_KEYS = 3

/** How long a mirror fetch that listed a key confirms it (protocol, "Key consistency"). */
internal val CONFIRMATION = 1.days

/** Three keys on first sight, then at most two new ones a month with 30-day rotation; one more for slack. */
private const val MAX_NEW_KEYS = 6
private val CHURN_WINDOW = 30.days
private val SEEN_KEPT = 90.days
