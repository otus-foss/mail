package com.otusfoss.mail.core.relay.data.privacypass

import com.otusfoss.mail.core.relay.data.crypto.BlindRsa
import com.otusfoss.mail.core.relay.data.crypto.ModularArithmetic
import com.otusfoss.mail.core.relay.data.crypto.NatArithmetic
import com.otusfoss.mail.core.relay.data.crypto.platformArithmetic
import com.otusfoss.mail.core.relay.data.crypto.sha256
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.time.Instant

/** The client against the Otus relay's own interop vectors, byte for byte. */
class RelayInteropVectorsTest {
    private val vectors = RelayInteropVectors
    private val key = assertNotNull(TokenKey.of(lenientBase64Url.decode(vectors.tokenKey)))
    private val challenge = relayChallenge(vectors.ISSUER)

    @Test
    fun matchesTheRelayChallengeAndKey() {
        assertEquals(vectors.CHALLENGE_BASE64URL, lenientBase64Url.encode(challenge))
        assertContentEquals(vectors.challengeDigest, sha256(challenge))
        assertContentEquals(vectors.keyId, key.id)
        assertEquals(vectors.TRUNCATED_KEY_ID.toByte(), key.truncatedId)
    }

    @Test
    fun readsTheRelayDirectory() {
        val json =
            """
            {"issuer-request-uri": "/token-request",
             "token-keys": [{"token-type": 2, "not-before": ${vectors.NOT_BEFORE},
                             "token-key": "${vectors.tokenKey}"}],
             "otus-batch-request-uri": "/v1/token-batch", "otus-batch-max": 100}
            """
        val directory = assertNotNull(IssuerDirectory.parse(json))

        assertEquals(key.idText, directory.issuingKey(Instant.fromEpochSeconds(vectors.NOT_BEFORE))?.idText)
        assertNull(directory.issuingKey(Instant.fromEpochSeconds(vectors.NOT_BEFORE - 1)))
        assertEquals(100, directory.batchMax)
    }

    @Test
    fun issuesTheRelayTokensInPureKotlin() = issueAll(NatArithmetic)

    @Test
    fun issuesTheRelayTokensWithThePlatformArithmetic() = issueAll(platformArithmetic)

    @Test
    fun solvesTheRelayProofOfWorkWithTheSmallestSolution() =
        runTest {
            val header = solve(PowChallenge(vectors.POW_CHALLENGE, vectors.POW_BITS), Dispatchers.Default)

            assertEquals("${vectors.POW_CHALLENGE}.${base64Url.encode(vectors.powSolution)}", header)
            // 18 zero bits: the check ends inside a byte, so counting whole zero bytes would refuse it.
            assertEquals(18, leadingZeroBits(sha256(base64Url.decode(vectors.POW_CHALLENGE) + vectors.powSolution)))
        }

    private fun issueAll(arithmetic: ModularArithmetic) {
        val issuances = vectors.issuances.map(::Issuance)
        val signer = BlindRsa(key.rsa, arithmetic)

        val tokens =
            issuances.map { issuance ->
                val input = tokenInput(issuance.nonce, challenge, key)
                val mask = Random(issuance.nonce.contentHashCode()).nextBytes(256)
                val blinding = assertNotNull(signer.blind(input, issuance.salt, issuance.blind, mask))
                assertContentEquals(issuance.request, tokenRequest(key, blinding.blindedMessage))
                input + assertNotNull(signer.finalize(input, issuance.blindSignature, blinding))
            }

        assertEquals(issuances.map { it.token.toList() }, tokens.map { it.toList() })
        val response = issuances.fold(ByteArray(0)) { body, issuance -> body + issuance.blindSignature }
        assertEquals(issuances.map { it.blindSignature.toList() }, batchSignatures(response, 3)?.map { it.toList() })
    }

    private class Issuance(
        values: ByteArray,
    ) {
        private val parts =
            listOf(32, 48, 256, 259, 256, TOKEN_LENGTH)
                .runningFold(0, Int::plus)
                .zipWithNext { from, to -> values.copyOfRange(from, to) }

        val nonce = parts[0]
        val salt = parts[1]
        val blind = parts[2]
        val request = parts[3]
        val blindSignature = parts[4]
        val token = parts[5]
    }
}
