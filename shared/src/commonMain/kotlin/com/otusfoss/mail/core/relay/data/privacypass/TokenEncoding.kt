package com.otusfoss.mail.core.relay.data.privacypass

import com.otusfoss.mail.core.relay.data.crypto.sha256
import com.otusfoss.mail.core.relay.domain.RelayEndpoint
import kotlin.io.encoding.Base64

/** Token type 2, Blind RSA (2048-bit) (RFC 9578, 8.2.2). */
internal const val TOKEN_TYPE = 2

/** Nk: the length of a blinded message, a blind signature, and an authenticator. */
internal const val SIGNATURE_LENGTH = 256

internal const val NONCE_LENGTH = 32

/** token_type, nonce, challenge_digest, and token_key_id: the part of a token the authenticator signs. */
internal const val TOKEN_INPUT_LENGTH = 2 + NONCE_LENGTH + 32 + 32

internal const val TOKEN_LENGTH = TOKEN_INPUT_LENGTH + SIGNATURE_LENGTH

private const val TOKEN_REQUEST_LENGTH = 2 + 1 + SIGNATURE_LENGTH
private const val COUNT_LENGTH = 2
private const val MAX_REDEMPTION_CONTEXT = 32
private const val BYTE_MASK = 0xFF

/** Base64url without padding, as tokens and proof-of-work values travel in headers. */
internal val base64Url = Base64.UrlSafe.withPadding(Base64.PaddingOption.ABSENT)

/** Base64url with or without padding, as an issuer directory may publish keys either way. */
internal val lenientBase64Url = Base64.UrlSafe.withPadding(Base64.PaddingOption.PRESENT_OPTIONAL)

/**
 * The relay's name as issuer and origin in its challenge, and the start of its pool's name: the
 * host in lowercase without a trailing dot, so one relay never gets two challenges or pools.
 */
internal val RelayEndpoint.issuerName: String get() = host.lowercase().trimEnd('.')

/** A TokenChallenge of type 2 (RFC 9577, 2.1). */
internal fun tokenChallenge(
    issuerName: String,
    redemptionContext: ByteArray,
    originInfo: String,
): ByteArray {
    require(redemptionContext.size <= MAX_REDEMPTION_CONTEXT) { "A redemption context has at most 32 bytes" }
    val issuer = issuerName.encodeToByteArray()
    val origin = originInfo.encodeToByteArray()
    return TOKEN_TYPE.twoBytes() + issuer.size.twoBytes() + issuer + redemptionContext.size.toByte() +
        redemptionContext + origin.size.twoBytes() + origin
}

/**
 * The fixed challenge of a relay at [host]: it names itself as issuer and origin, with no
 * redemption context, since tokens are fetched before any tunnel asks for one.
 */
internal fun relayChallenge(host: String): ByteArray = tokenChallenge(host, ByteArray(0), host)

/** The part of a token its authenticator signs (RFC 9578, 6.1). */
internal fun tokenInput(
    nonce: ByteArray,
    challenge: ByteArray,
    key: TokenKey,
): ByteArray = TOKEN_TYPE.twoBytes() + nonce + sha256(challenge) + key.id

/** A TokenRequest (RFC 9578, 6.1). */
internal fun tokenRequest(
    key: TokenKey,
    blindedMessage: ByteArray,
): ByteArray = TOKEN_TYPE.twoBytes() + key.truncatedId + blindedMessage

/** The body of a batch request: the count, then each TokenRequest. */
internal fun batchRequest(requests: List<ByteArray>): ByteArray {
    require(requests.all { it.size == TOKEN_REQUEST_LENGTH }) { "Every request is one TokenRequest" }
    val body = ByteArray(COUNT_LENGTH + requests.size * TOKEN_REQUEST_LENGTH)
    requests.size.twoBytes().copyInto(body)
    requests.forEachIndexed { index, request -> request.copyInto(body, COUNT_LENGTH + index * TOKEN_REQUEST_LENGTH) }
    return body
}

/** The [count] blind signatures of a batch response body, or null when it is not exactly that many. */
internal fun batchSignatures(
    body: ByteArray,
    count: Int,
): List<ByteArray>? =
    body
        .takeIf { it.size == count * SIGNATURE_LENGTH }
        ?.let {
            (0 until count).map { index ->
                body.copyOfRange(index * SIGNATURE_LENGTH, (index + 1) * SIGNATURE_LENGTH)
            }
        }

/** The `Proxy-Authorization` value that spends [token], given in base64url. */
internal fun tokenHeader(token: String): String = "$TOKEN_HEADER_START$token\""

private const val TOKEN_HEADER_START = "PrivateToken token=\""

private fun Int.twoBytes(): ByteArray = byteArrayOf((this ushr Byte.SIZE_BITS).toByte(), (this and BYTE_MASK).toByte())
