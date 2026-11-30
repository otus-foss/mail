package com.otusfoss.mail.core.relay.data.privacypass

import com.otusfoss.mail.core.relay.domain.RelayEndpoint
import com.otusfoss.mail.core.relay.domain.RelayKeyProblem
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext
import kotlin.time.Clock
import kotlin.time.Instant

/**
 * One refresh of a relay's pool: read its issuer directory, apply the key consistency rules, fetch a
 * batch when the pool is low, and have [mirror] confirm keys it has not confirmed yet. Every failure
 * is an [IssuanceDeferred].
 */
internal class TokenRefill(
    private val issuer: TokenIssuer,
    private val pool: TokenPool,
    private val activities: RelayActivities,
    private val mirror: suspend (RelayEndpoint) -> Set<String>?,
    private val clock: Clock,
    private val policy: TokenPolicy,
) {
    /** Refreshes [endpoint]'s pool; without [issue], only the directory is read and its rules applied. */
    suspend fun run(
        endpoint: RelayEndpoint,
        issue: Boolean,
    ) {
        val now = clock.now()
        val (directory, record) = checkedDirectory(endpoint, now)
        if (!issue) return
        val key = directory.issuingKey(now) ?: throw IssuanceDeferred("The relay has no key to issue with")
        if (record.tokenCount < policy.refillBelow) {
            // While a problem lasts, one token is enough for the tunnel that checks the mirror again.
            issueBatch(endpoint, directory, key, if (record.problem == null) policy.batchSize else 1)
        }
        val listed = directory.keys.map { it.key.idText }.toSet()
        if (record.confirmed.containsAll(listed) && record.problem == null) return
        val checked = checkMirror(endpoint, listed)
        // The mirror's tunnel may have spent the only token, as after a recheck.
        if (checked.problem == null && checked.usableCount < policy.refillBelow) {
            issueBatch(endpoint, directory, key, policy.batchSize)
        }
    }

    private suspend fun checkedDirectory(
        endpoint: RelayEndpoint,
        now: Instant,
    ): Pair<IssuerDirectory, RelayTokenRecord> {
        val name = endpoint.poolName
        if (!pool.record(name).mirrorRecheckDue(now)) throw IssuanceDeferred("The relay's keys are not in its mirror")
        val directory = issuer.directory(endpoint)
        val record = pool.update(name) { it.withDirectory(directory, now) }
        if (record.problem == RelayKeyProblem.TooManyKeys) throw IssuanceDeferred("The relay's keys look inconsistent")
        return directory to record
    }

    private suspend fun issueBatch(
        endpoint: RelayEndpoint,
        directory: IssuerDirectory,
        key: TokenKey,
        count: Int,
    ) {
        val issued = issuer.issue(endpoint, directory, key, count)
        pool.update(endpoint.poolName) { it.withTokens(key.idText, issued) }
    }

    /** Runs [mirror] marked with [MirrorCheck], so only its tunnel may spend an unconfirmed key's token. */
    private suspend fun checkMirror(
        endpoint: RelayEndpoint,
        listed: Set<String>,
    ): RelayTokenRecord {
        val name = endpoint.poolName
        activities.checkingMirror.update { it + name }
        val mirrored = runCatching { withContext(MirrorCheck(name)) { mirror(endpoint) } }
        activities.checkingMirror.update { it - name }
        val failure = mirrored.exceptionOrNull()
        if (failure is CancellationException) throw failure
        if (failure != null) throw IssuanceDeferred("The relay's key mirror could not be read", cause = failure)
        return pool.update(name) { it.withMirror(listed, mirrored.getOrNull()?.let(::keyIdsOf), clock.now()) }
    }
}
