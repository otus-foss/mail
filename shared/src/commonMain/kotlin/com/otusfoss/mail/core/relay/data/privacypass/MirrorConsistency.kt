package com.otusfoss.mail.core.relay.data.privacypass

import com.otusfoss.mail.core.relay.domain.RelayKeyProblem
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.hours
import kotlin.time.Instant

/**
 * This record after the relay's key mirror answered at [now] with [mirror], the issuer directory
 * format of which only `token-keys` counts, or null when the relay has none (protocol, "Key
 * consistency"). Without a mirror, the [directory]'s keys confirm themselves. A mirror with more than
 * three keys, or one that lacks a key the directory lists, stops the app using the relay and drops
 * every token. Otherwise each key it lists is confirmed for a day, the tokens of keys it no longer
 * lists are dropped, and the issuing key is checked against the directory.
 */
internal fun RelayTokenRecord.withMirror(
    mirror: IssuerDirectory?,
    directory: IssuerDirectory,
    now: Instant,
): RelayTokenRecord {
    val listed = directory.keys.map { it.key.idText }
    val mirrored = mirror?.keys?.associate { it.key.idText to it.notBeforeSeconds }.orEmpty()
    val seconds = now.epochSeconds
    return when {
        mirror == null -> copy(hasMirror = false, confirmed = listed.associateWith { seconds }, mirrorProblem = null)
        mirror.tokenKeys.size > MAX_KEYS -> refusedByMirror(RelayKeyProblem.TooManyKeys, now)
        !mirrored.keys.containsAll(listed) -> refusedByMirror(RelayKeyProblem.KeyNotInMirror, now)
        else -> confirming(mirrored, now).withIssuingCheck(directory, now)
    }
}

/**
 * This record after the mirror could not be read at [now]: keys confirmed within a day stay
 * usable; when none is, the app stops using the relay until a fetch succeeds.
 */
internal fun RelayTokenRecord.withMirrorFailure(now: Instant): RelayTokenRecord {
    val anyConfirmed = confirmed.values.any { now.epochSeconds - it < CONFIRMATION.inWholeSeconds }
    val failed = mirrorProblem ?: RelayKeyProblem.MirrorUnreachable.takeUnless { anyConfirmed }
    return copy(hasMirror = true, mirrorProblem = failed)
}

/**
 * This record after checking that the [directory] lists the mirror's issuing key at [now] with the
 * mirror's not-before time; when it does not, the relay is not used.
 */
internal fun RelayTokenRecord.withIssuingCheck(
    directory: IssuerDirectory,
    now: Instant,
): RelayTokenRecord {
    if (hasMirror != true || mirrorProblem != null) return this
    val issuing = mirrorIssuingKey(now)
    val listed = directory.keys.any { it.key.idText == issuing && it.notBeforeSeconds == mirrorKeys[issuing] }
    return if (listed) this else refusedByMirror(RelayKeyProblem.IssuingKeyMismatch, now)
}

/**
 * The key to request tokens for at [now]: with a mirror, its listed key with the newest not-before
 * that has passed, found in the [directory]; without one, the directory's own choice.
 */
internal fun RelayTokenRecord.issuingKey(
    directory: IssuerDirectory,
    now: Instant,
): TokenKey? {
    if (hasMirror != true) return directory.issuingKey(now)
    val issuing = mirrorIssuingKey(now)
    return directory.keys.firstOrNull { it.key.idText == issuing }?.key
}

/**
 * Whether the mirror is due for a fetch at [now], for a directory listing [listed]: always while
 * the app does not know of a mirror, as asking costs nothing without one; with one, when a key is
 * unconfirmed or the last fetch is [MIRROR_REFRESH] old. After the mirror disagreed with the
 * directory, once a day.
 */
internal fun RelayTokenRecord.mirrorDue(
    listed: Collection<String>,
    now: Instant,
): Boolean =
    when {
        mirrorProblem in DISAGREEMENTS -> now.epochSeconds - checkedAt >= RECHECK.inWholeSeconds
        hasMirror != true -> true
        else -> mirrorStale(now) || listed.any { !isConfirmed(it, now) }
    }

/** Whether a relay with a mirror should fetch it again soon, before its keys' confirmations run out. */
internal fun RelayTokenRecord.mirrorStale(now: Instant): Boolean =
    hasMirror == true && now.epochSeconds - mirroredAt >= MIRROR_REFRESH.inWholeSeconds

/** Whether a relay whose mirror disagreed with its directory is due for another look. */
internal fun RelayTokenRecord.mirrorRecheckDue(now: Instant): Boolean =
    mirrorProblem !in DISAGREEMENTS || now.epochSeconds - checkedAt >= RECHECK.inWholeSeconds

/** A key's not-before time in seconds; one without counts as always valid. */
private val PublishedKey.notBeforeSeconds: Long get() = notBefore?.epochSeconds ?: 0

private fun RelayTokenRecord.mirrorIssuingKey(now: Instant): String? =
    mirrorKeys.filterValues { it <= now.epochSeconds }.maxByOrNull { it.value }?.key

private fun RelayTokenRecord.confirming(
    mirrored: Map<String, Long>,
    now: Instant,
): RelayTokenRecord =
    copy(
        tokens = tokens.filterKeys { it in mirrored },
        hasMirror = true,
        mirrorKeys = mirrored,
        mirroredAt = now.epochSeconds,
        confirmed = mirrored.mapValues { now.epochSeconds },
        mirrorProblem = null,
    )

private fun RelayTokenRecord.refusedByMirror(
    reason: RelayKeyProblem,
    now: Instant,
): RelayTokenRecord = refused(now).copy(hasMirror = true, mirrorProblem = reason)

/** Mirror answers that stop the app using the relay until a later look, unlike an unreachable mirror. */
private val DISAGREEMENTS =
    setOf(RelayKeyProblem.TooManyKeys, RelayKeyProblem.KeyNotInMirror, RelayKeyProblem.IssuingKeyMismatch)

/** Refresh well before a day passes, so a confirmation never runs out while the mirror answers. */
private val MIRROR_REFRESH = 12.hours
private val RECHECK = 1.days
