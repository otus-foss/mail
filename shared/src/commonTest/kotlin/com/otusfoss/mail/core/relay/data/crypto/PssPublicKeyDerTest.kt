package com.otusfoss.mail.core.relay.data.crypto

import com.otusfoss.mail.core.relay.data.privacypass.TokenVectors
import com.otusfoss.mail.core.relay.data.privacypass.positive
import com.otusfoss.mail.core.relay.data.privacypass.testSpki
import com.otusfoss.mail.testing.hex
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class PssPublicKeyDerTest {
    private val spki = TokenVectors.publicKey

    @Test
    fun readsTheRfcKey() {
        val key = assertNotNull(pssPublicKeyOf(spki))

        assertEquals(2048, key.bits)
        assertContentEquals(hex("010001"), key.exponent)
        assertContentEquals(spki.copyOfRange(spki.size - 5 - 256, spki.size - 5), key.modulus)
    }

    @Test
    fun readsWhatTheTestBuilderWrites() {
        val modulus = ByteArray(256) { (it * 7 + 1).toByte() }.also { it[0] = 0xC1.toByte() }
        val key = assertNotNull(pssPublicKeyOf(testSpki(positive(modulus))))

        assertContentEquals(modulus, key.modulus)
        assertContentEquals(spki, testSpki(positive(assertNotNull(pssPublicKeyOf(spki)).modulus)))
    }

    @Test
    fun refusesAnythingElse() {
        val salt32 = spki.copyOf().also { it[66] = 0x20 }
        val rsaEncryption = spki.copyOf().also { it[16] = 0x01 }
        val longLength = hex("3083000152") + spki.copyOfRange(4, spki.size)
        val indefinite = spki.copyOf().also { it[1] = 0x80.toByte() }
        val unusedBits = spki.copyOf().also { it[71] = 0x01 }

        listOf(
            ByteArray(0),
            spki + 0,
            spki.copyOf(spki.size - 1),
            salt32,
            rsaEncryption,
            longLength,
            indefinite,
            unusedBits,
            testSpki(ByteArray(256) { 0x55 }, exponent = hex("000101")),
            testSpki(hex("0000") + ByteArray(255) { -1 }),
            testSpki(ByteArray(256) { -1 }),
            testSpki(hex("00")),
            testSpki(positive(ByteArray(256) { -1 }), exponent = hex("00")),
        ).forEach { assertNull(pssPublicKeyOf(it), it.toHexString()) }
    }
}
