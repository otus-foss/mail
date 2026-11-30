package com.otusfoss.mail.core.relay.data.privacypass

import com.otusfoss.mail.core.relay.data.RelayHttp
import com.otusfoss.mail.core.relay.data.RelayRequest
import com.otusfoss.mail.core.relay.data.RelayResponse
import com.otusfoss.mail.core.relay.data.RelayUnreachable
import com.otusfoss.mail.core.relay.data.crypto.BlindRsa
import com.otusfoss.mail.core.relay.data.crypto.Blinding
import com.otusfoss.mail.core.relay.data.crypto.secureRandomBytes
import com.otusfoss.mail.core.relay.domain.RelayEndpoint
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

/** Tokens could not be fetched now; try again after [retryAfter], or after the caller's own pause when null. */
internal class IssuanceDeferred(
    message: String,
    val retryAfter: Duration? = null,
    cause: Throwable? = null,
) : Exception(message, cause)

/**
 * Fetches Privacy Pass tokens from a relay over [http], each request on its own connection: the
 * issuer directory, then per batch one proof of work and one `/v1/token-batch` request. Blinding,
 * finalizing, and the proof of work run on [dispatcher]. Every failure is an [IssuanceDeferred].
 */
internal class TokenIssuer(
    private val http: RelayHttp,
    private val random: (Int) -> ByteArray = ::secureRandomBytes,
    private val dispatcher: CoroutineDispatcher = Dispatchers.Default,
) {
    suspend fun directory(endpoint: RelayEndpoint): IssuerDirectory {
        val request = RelayRequest(GET, IssuerDirectory.PATH, listOf(ACCEPT to DIRECTORY_TYPE))
        val response = send(endpoint, request).successful()
        return IssuerDirectory.parse(response.body.decodeToString())
            ?: throw IssuanceDeferred("The relay's issuer directory does not read")
    }

    /**
     * Up to [count] new tokens for [key], as base64url, capped at the directory's batch limit. A token
     * whose signature does not verify under [key] is left out; when none does, nothing was issued.
     */
    suspend fun issue(
        endpoint: RelayEndpoint,
        directory: IssuerDirectory,
        key: TokenKey,
        count: Int,
    ): List<String> {
        val size = minOf(count, directory.batchMax ?: count)
        val challenge = relayChallenge(endpoint.host)
        val pending = withContext(dispatcher) { List(size) { PendingToken.start(key, challenge, random) } }
        val body = batchRequest(pending.map { tokenRequest(key, it.blinding.blindedMessage) })
        val response = withWork(endpoint) { work -> batch(endpoint, directory.batchPath, body, work) }
        val signatures =
            batchSignatures(response.body, size)
                ?: throw IssuanceDeferred("The relay answered a batch of $size with ${response.body.size} bytes")
        val tokens = withContext(dispatcher) { pending.zip(signatures, PendingToken::finish).filterNotNull() }
        return tokens.ifEmpty { throw IssuanceDeferred("No token the relay signed verifies") }
    }

    /** Sends a request with a fresh proof of work, and once more with another when the relay refuses the work. */
    private suspend fun withWork(
        endpoint: RelayEndpoint,
        request: suspend (work: String?) -> RelayResponse,
    ): RelayResponse {
        val first = request(work(endpoint))
        val response = if (first.status == FORBIDDEN) request(work(endpoint)) else first
        return response.successful()
    }

    /** A solved `Otus-PoW` value, or null when the relay asks for no work. */
    private suspend fun work(endpoint: RelayEndpoint): String? {
        val response = send(endpoint, RelayRequest(GET, PowChallenge.PATH, listOf(ACCEPT to JSON_TYPE)))
        if (response.status == NOT_FOUND) return null
        val puzzle =
            PowChallenge.parse(response.successful().body.decodeToString())
                ?: throw IssuanceDeferred("The relay's proof-of-work challenge does not read")
        return try {
            solve(puzzle, dispatcher)
        } catch (expected: IllegalArgumentException) {
            throw IssuanceDeferred("The relay's proof-of-work challenge is unusable", cause = expected)
        }
    }

    private suspend fun batch(
        endpoint: RelayEndpoint,
        path: String,
        body: ByteArray,
        work: String?,
    ): RelayResponse {
        val headers =
            listOfNotNull(
                CONTENT_TYPE to BATCH_REQUEST_TYPE,
                ACCEPT to BATCH_RESPONSE_TYPE,
                work?.let { PowChallenge.HEADER to it },
            )
        return send(endpoint, RelayRequest(POST, path, headers, body))
    }

    private suspend fun send(
        endpoint: RelayEndpoint,
        request: RelayRequest,
    ): RelayResponse =
        try {
            http.exchange(endpoint, request)
        } catch (unreachable: RelayUnreachable) {
            throw IssuanceDeferred("The relay could not be reached", cause = unreachable)
        }
}

/** One token on its way: its nonce and signed input, and the blinding of that input. */
private class PendingToken(
    val input: ByteArray,
    val blinding: Blinding,
    val signer: BlindRsa,
) {
    /** The finished token in base64url, or null when [signature] does not verify. */
    fun finish(signature: ByteArray): String? =
        signer.finalize(input, signature, blinding)?.let { authenticator -> base64Url.encode(input + authenticator) }

    companion object {
        fun start(
            key: TokenKey,
            challenge: ByteArray,
            random: (Int) -> ByteArray,
        ): PendingToken {
            val input = tokenInput(random(NONCE_LENGTH), challenge, key)
            val signer = BlindRsa(key.rsa)
            return PendingToken(input, signer.blind(input, random), signer)
        }
    }
}

/** This response when it is a 200; otherwise an [IssuanceDeferred], with the relay's `Retry-After` when busy. */
private fun RelayResponse.successful(): RelayResponse =
    when (status) {
        OK -> this
        TOO_MANY_REQUESTS, UNAVAILABLE -> throw IssuanceDeferred("The relay is busy ($status)", retryAfter())
        else -> throw IssuanceDeferred("The relay answered $status")
    }

/** The `Retry-After` delay in seconds; an HTTP date is not read. */
private fun RelayResponse.retryAfter(): Duration? =
    header("Retry-After")
        ?.trim()
        ?.toLongOrNull()
        ?.takeIf {
            it >= 0
        }?.seconds

private const val GET = "GET"
private const val POST = "POST"
private const val ACCEPT = "Accept"
private const val CONTENT_TYPE = "Content-Type"
private const val DIRECTORY_TYPE = "application/private-token-issuer-directory"
private const val JSON_TYPE = "application/json"
private const val BATCH_REQUEST_TYPE = "application/x-otus-private-token-batch-request"
private const val BATCH_RESPONSE_TYPE = "application/x-otus-private-token-batch-response"
private const val OK = 200
private const val FORBIDDEN = 403
private const val NOT_FOUND = 404
private const val TOO_MANY_REQUESTS = 429
private const val UNAVAILABLE = 503
