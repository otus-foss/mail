package com.otusfoss.mail.core.relay.data.crypto

/** An RSA public key: its [modulus] without leading zero bytes, and its public [exponent]. */
internal class RsaPublicKey(
    modulus: ByteArray,
    val exponent: ByteArray,
) {
    val modulus: ByteArray = modulus.withoutLeadingZeros()

    val bits: Int = this.modulus.firstOrNull()?.let { length * Byte.SIZE_BITS - it.countLeadingZeroBits() } ?: 0

    /** The length of a signature or blinded message, in bytes. */
    val length: Int get() = modulus.size
}

/** A blinded message for the signer, and the [inverse] of its blind, which finalizing needs. */
internal class Blinding(
    val blindedMessage: ByteArray,
    val inverse: ByteArray,
)

/**
 * The client of RSABSSA-SHA384-PSS-Deterministic (RFC 9474): the message is signed as it is
 * (PrepareIdentity), encoded with EMSA-PSS, SHA-384, MGF1-SHA-384, and a 48-byte salt, as Privacy
 * Pass token type 2 asks (RFC 9578, sections 6 and 8.2.2).
 */
internal class BlindRsa(
    private val key: RsaPublicKey,
    private val arithmetic: ModularArithmetic = platformArithmetic,
) {
    /** Blinds [message] with a fresh salt and blind from [random]. */
    fun blind(
        message: ByteArray,
        random: (Int) -> ByteArray = ::secureRandomBytes,
    ): Blinding {
        repeat(MAX_BLINDING_TRIES) {
            val blinding = blind(message, random(SALT_LENGTH), randomBelowModulus(random), randomBelowModulus(random))
            if (blinding != null) return blinding
        }
        error("Blinding failed $MAX_BLINDING_TRIES times")
    }

    /**
     * Blind (RFC 9474, 4.2) with [salt] and the blind [r], both of which must be secret and random.
     * The inverse of r is found as `mask * inverse(r * mask)`, so the variable-time inversion never
     * sees r itself. Null when r has no inverse, so the caller tries again with another.
     */
    fun blind(
        message: ByteArray,
        salt: ByteArray,
        r: ByteArray,
        mask: ByteArray,
    ): Blinding? {
        require(salt.size == SALT_LENGTH) { "Token type 2 uses a $SALT_LENGTH-byte salt" }
        val encoded = pssEncode(message, key.bits - 1, salt)
        require(arithmetic.inverse(encoded, key.modulus) != null) { "The message shares a factor with the key" }
        val maskedInverse = arithmetic.inverse(arithmetic.multiply(r, mask, key.modulus), key.modulus) ?: return null
        val blinded = arithmetic.multiply(encoded, arithmetic.power(r, key.exponent, key.modulus), key.modulus)
        return Blinding(blinded, arithmetic.multiply(maskedInverse, mask, key.modulus))
    }

    /** Finalize (RFC 9474, 4.4): the signature on [message], or null when [blindSignature] is not a valid one. */
    fun finalize(
        message: ByteArray,
        blindSignature: ByteArray,
        blinding: Blinding,
    ): ByteArray? {
        if (blindSignature.size != key.length || !blindSignature.unsignedLessThan(key.modulus)) return null
        val signature = arithmetic.multiply(blindSignature, blinding.inverse, key.modulus)
        return signature.takeIf { verify(message, it) }
    }

    /** RSASSA-PSS-VERIFY (RFC 8017, 8.1.2) with this variant's parameters. */
    fun verify(
        message: ByteArray,
        signature: ByteArray,
    ): Boolean {
        if (signature.size != key.length || !signature.unsignedLessThan(key.modulus)) return false
        val encodedBits = key.bits - 1
        val representative = arithmetic.power(signature, key.exponent, key.modulus)
        val encodedLength = (encodedBits + Byte.SIZE_BITS - 1) / Byte.SIZE_BITS
        val encoded = representative.copyOfRange(representative.size - encodedLength, representative.size)
        val fits = representative.copyOfRange(0, representative.size - encodedLength).isZero()
        return fits && pssVerify(message, encoded, encodedBits, SALT_LENGTH)
    }

    /** A uniformly random number from 1 to the modulus less one, by rejection sampling. */
    private fun randomBelowModulus(random: (Int) -> ByteArray): ByteArray {
        val topMask = TOP_BYTE ushr (key.length * Byte.SIZE_BITS - key.bits)
        repeat(MAX_SAMPLES) {
            val candidate = random(key.length)
            candidate[0] = (candidate[0].toInt() and topMask).toByte()
            if (!candidate.isZero() && candidate.unsignedLessThan(key.modulus)) return candidate
        }
        error("No random number below the modulus in $MAX_SAMPLES tries")
    }

    companion object {
        const val SALT_LENGTH = SHA384_LENGTH
    }
}

private const val MAX_BLINDING_TRIES = 8

/** Each sample is below the modulus with probability over one half, so this many never all miss. */
private const val MAX_SAMPLES = 128
private const val TOP_BYTE = 0xFF
