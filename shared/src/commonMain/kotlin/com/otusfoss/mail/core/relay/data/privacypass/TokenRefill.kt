package com.otusfoss.mail.core.relay.data.privacypass

import com.otusfoss.mail.core.relay.domain.RelayEndpoint
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext
import kotlin.time.Clock
import kotlin.time.Instant

/**
 * One refresh of a relay's pool: read its issuer directory and apply the key consistency rules,
 * have [mirror] fetch the relay's key mirror when it is due, take the issuing key from the mirror
 * (or the directory, without one), and fetch a batch when the pool is low. [mirror] returns the
 * mirror document, null when the relay has none, and throws when it cannot be read. Every failure
 * is an [IssuanceDeferred].
 */
internal class TokenRefill(
    private val issuer: TokenIssuer,
    private val pool: TokenPool,
    private val activities: RelayActivities,
    private val mirror: suspend (RelayEndpoint) -> String?,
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
        if (record.mirrorDue(directory.keys.map { it.key.idText }, now)) checkMirror(endpoint, directory, record, now)
        val current = pool.update(endpoint.poolName) { it.withIssuingCheck(directory, now) }
        val key =
            current.issuingKey(directory, now)?.takeIf { current.problem == null }
                ?: throw IssuanceDeferred("The relay is not used now: ${current.problem ?: "no issuing key"}")
        if (current.usableCount(now) < policy.refillBelow) issueBatch(endpoint, directory, key, policy.batchSize)
    }

    private suspend fun checkedDirectory(
        endpoint: RelayEndpoint,
        now: Instant,
    ): Pair<IssuerDirectory, RelayTokenRecord> {
        val name = endpoint.poolName
        if (!pool.record(name).mirrorRecheckDue(now)) throw IssuanceDeferred("The relay's mirror disagreed with it")
        val directory = issuer.directory(endpoint)
        val record = pool.update(name) { it.withDirectory(directory, now) }
        if (record.directoryProblem != null) throw IssuanceDeferred("The relay's keys look inconsistent")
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
        directory: IssuerDirectory,
        record: RelayTokenRecord,
        now: Instant,
    ) {
        val name = endpoint.poolName
        if (record.tokenCount == 0 && record.hasMirror != false) issueForMirror(endpoint, directory, record, now)
        activities.checkingMirror.update { it + name }
        val fetched = runCatching { withContext(MirrorCheck(name)) { mirror(endpoint) } }
        activities.checkingMirror.update { it - name }
        val failure = fetched.exceptionOrNull()
        if (failure is CancellationException) throw failure
        val text = fetched.getOrNull()
        val document = text?.let(IssuerDirectory::parse)
        if (failure != null || (text != null && document == null)) {
            pool.update(name) { it.withMirrorFailure(now) }
            throw IssuanceDeferred("The relay's key mirror could not be read", cause = failure)
        }
        pool.update(name) { it.withMirror(document, directory, now) }
    }

    /**
     * Tokens for the tunnel that fetches the mirror, which no confirmed key can pay for yet: before
     * the first fetch a whole batch, from the directory's key; after it, one.
     */
    private suspend fun issueForMirror(
        endpoint: RelayEndpoint,
        directory: IssuerDirectory,
        record: RelayTokenRecord,
        now: Instant,
    ) {
        val key =
            record.issuingKey(directory, now) ?: directory.issuingKey(now)
                ?: throw IssuanceDeferred("The relay has no key to issue with")
        issueBatch(endpoint, directory, key, if (record.hasMirror == null) policy.batchSize else 1)
    }
}
