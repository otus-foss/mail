package com.otusfoss.mail.core.relay.data.privacypass

import com.otusfoss.mail.core.relay.data.crypto.BlindRsa
import com.otusfoss.mail.core.relay.data.crypto.ModularArithmetic
import com.otusfoss.mail.core.relay.data.crypto.NatArithmetic
import com.otusfoss.mail.core.relay.data.crypto.platformArithmetic
import com.otusfoss.mail.core.relay.data.crypto.sha256
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertNotNull

/** RFC 9578, appendix A.2, through the same steps the token issuer takes. */
class IssuanceVectorsTest {
    private val key = assertNotNull(TokenKey.of(TokenVectors.publicKey))

    @Test
    fun namesTheKeyBySha256OfItsSpki() {
        assertContentEquals(sha256(TokenVectors.publicKey), key.id)
        assertEquals(key.id.last(), key.truncatedId)
        assertEquals(64, key.idText.length)
    }

    @Test
    fun reproducesEveryVectorInPureKotlin() = TokenVectors.all.forEach { check(it, NatArithmetic) }

    @Test
    fun reproducesEveryVectorWithThePlatformArithmetic() = TokenVectors.all.forEach { check(it, platformArithmetic) }

    private fun check(
        vector: TokenVector,
        arithmetic: ModularArithmetic,
    ) {
        val signer = BlindRsa(key.rsa, arithmetic)
        val input = tokenInput(vector.nonce, vector.challenge, key)
        val mask = Random(vector.nonce.contentHashCode()).nextBytes(255)

        val blinding = assertNotNull(signer.blind(input, vector.salt, vector.blind, mask))
        val authenticator = assertNotNull(signer.finalize(input, vector.response, blinding))

        assertContentEquals(vector.request, tokenRequest(key, blinding.blindedMessage))
        assertContentEquals(vector.token, input + authenticator)
    }
}
