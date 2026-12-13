package com.otusfoss.mail.core.relay.data.crypto

import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class BlindRsaTest {
    private val vector = RsaBssaVector
    private val key = RsaPublicKey(vector.modulus, vector.exponent)

    @Test
    fun encodesTheVectorMessageWithItsSalt() {
        assertEquals(4096, key.bits)
        assertContentEquals(vector.encoded, pssEncode(vector.message, key.bits - 1, vector.salt))
    }

    @Test
    fun blindsAndFinalizesTheVectorInPureKotlin() = checkVector(NatArithmetic)

    @Test
    fun blindsAndFinalizesTheVectorWithThePlatformArithmetic() = checkVector(platformArithmetic)

    @Test
    fun verifiesOnlyTheRightSignature() {
        val signer = BlindRsa(key, NatArithmetic)
        val tampered = vector.signature.copyOf().also { it[100] = (it[100] + 1).toByte() }

        assertTrue(signer.verify(vector.message, vector.signature))
        assertFalse(signer.verify(vector.message, tampered))
        assertFalse(signer.verify(vector.message + 0, vector.signature))
        assertFalse(signer.verify(vector.message, vector.signature.copyOf(vector.signature.size - 1)))
    }

    @Test
    fun refusesABlindSignatureThatDoesNotUnblindToASignature() {
        val signer = BlindRsa(key, NatArithmetic)
        val blinding = Blinding(vector.blinded, vector.inverse)

        assertNull(signer.finalize(vector.message, vector.blinded, blinding))
        assertNull(signer.finalize(vector.message, vector.blindSignature.copyOf(10), blinding))
        assertNull(signer.finalize(vector.message, vector.modulus, blinding))
    }

    @Test
    fun blindsWithFreshRandomnessEachTime() {
        val signer = BlindRsa(key)
        val random = Random(7)
        val first = signer.blind(vector.message) { random.nextBytes(it) }
        val second = signer.blind(vector.message) { random.nextBytes(it) }

        assertFalse(first.blindedMessage.contentEquals(second.blindedMessage))
        assertEquals(key.length, first.blindedMessage.size)
    }

    @Test
    fun triesAgainWhenTheBlindHasNoInverse() {
        var maskedInverses = 0
        val flaky =
            object : ModularArithmetic by NatArithmetic {
                override fun inverse(
                    value: ByteArray,
                    modulus: ByteArray,
                ): ByteArray? {
                    maskedInverses++
                    // Every second call inverts the masked blind; refuse the first two of those.
                    return if (maskedInverses in setOf(2, 4)) null else NatArithmetic.inverse(value, modulus)
                }
            }
        val random = Random(9)

        val blinding = BlindRsa(key, flaky).blind(vector.message) { random.nextBytes(it) }

        assertEquals(6, maskedInverses)
        assertEquals(key.length, blinding.blindedMessage.size)
    }

    private fun checkVector(arithmetic: ModularArithmetic) {
        val signer = BlindRsa(key, arithmetic)
        val r = assertNotNull(arithmetic.inverse(vector.inverse, vector.modulus))
        val mask = Random(1).nextBytes(key.length - 1)

        val blinding = assertNotNull(signer.blind(vector.message, vector.salt, r, mask))

        assertContentEquals(vector.blinded, blinding.blindedMessage)
        assertContentEquals(vector.inverse, blinding.inverse)
        assertContentEquals(vector.signature, signer.finalize(vector.message, vector.blindSignature, blinding))
    }
}
