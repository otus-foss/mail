package com.otusfoss.mail.core.relay.data.privacypass

import com.otusfoss.mail.core.relay.data.crypto.sha256Hasher
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import kotlinx.coroutines.yield

/**
 * The `Otus-PoW` header value that solves [puzzle]: its challenge as the relay sent it, a dot, and
 * the solution in base64url, worked out on [dispatcher]. The search yields now and then, so
 * cancelling the caller stops it. Throws IllegalArgumentException for a challenge that is not
 * base64url, with or without padding, or asks for more than [maxBits] bits, so a relay cannot make
 * the phone work for minutes.
 */
internal suspend fun solve(
    puzzle: PowChallenge,
    dispatcher: CoroutineDispatcher,
    maxBits: Int = MAX_POW_BITS,
): String {
    require(puzzle.bits in 0..maxBits) { "The relay asks for ${puzzle.bits} bits of work" }
    val challenge = lenientBase64Url.decode(puzzle.challenge)
    val solution = withContext(dispatcher) { solution(challenge, puzzle.bits) }
    return "${puzzle.challenge}.${base64Url.encode(solution)}"
}

/** The first 8-byte counter whose SHA-256 digest after [challenge] starts with [bits] zero bits. */
internal suspend fun solution(
    challenge: ByteArray,
    bits: Int,
): ByteArray {
    val input = challenge + ByteArray(Long.SIZE_BYTES)
    val hash = sha256Hasher()
    var counter = 0L
    while (leadingZeroBits(hash(input.withCounter(challenge.size, counter))) < bits) {
        counter++
        if (counter % CANCEL_CHECK_INTERVAL == 0L) yield()
    }
    return input.copyOfRange(challenge.size, input.size)
}

/** The number of zero bits at the start of [hash], most significant bit first. */
internal fun leadingZeroBits(hash: ByteArray): Int {
    val first = hash.indexOfFirst { it != 0.toByte() }.takeIf { it >= 0 } ?: return hash.size * Byte.SIZE_BITS
    return first * Byte.SIZE_BITS + hash[first].countLeadingZeroBits()
}

/** These bytes with [counter] written big-endian at [offset]. */
private fun ByteArray.withCounter(
    offset: Int,
    counter: Long,
): ByteArray {
    for (index in 0 until Long.SIZE_BYTES) {
        this[offset + index] = (counter ushr ((Long.SIZE_BYTES - 1 - index) * Byte.SIZE_BITS)).toByte()
    }
    return this
}

/** The most work the app accepts: about 17 million hashes, some seconds on a phone. */
internal const val MAX_POW_BITS = 24

private const val CANCEL_CHECK_INTERVAL = 4096L
