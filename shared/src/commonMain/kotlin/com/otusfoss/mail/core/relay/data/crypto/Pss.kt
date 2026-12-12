package com.otusfoss.mail.core.relay.data.crypto

/**
 * EMSA-PSS-ENCODE (RFC 8017, 9.1.1) with SHA-384 and MGF1-SHA-384: [message] encoded for an RSA
 * key of [encodedBits] + 1 bits with [salt].
 */
internal fun pssEncode(
    message: ByteArray,
    encodedBits: Int,
    salt: ByteArray,
): ByteArray {
    val length = (encodedBits + Byte.SIZE_BITS - 1) / Byte.SIZE_BITS
    require(length >= SHA384_LENGTH + salt.size + 2) { "The key is too short for this salt" }
    val hash = sha384(PSS_PREFIX + sha384(message) + salt)
    val block = ByteArray(length - salt.size - SHA384_LENGTH - 2) + PSS_SEPARATOR + salt
    val masked = block.xor(mgf1(hash, block.size)).clearingTop(length, encodedBits)
    return masked + hash + PSS_TRAILER
}

/** EMSA-PSS-VERIFY (RFC 8017, 9.1.2) with SHA-384, MGF1-SHA-384, and a [saltLength]-byte salt. */
internal fun pssVerify(
    message: ByteArray,
    encoded: ByteArray,
    encodedBits: Int,
    saltLength: Int,
): Boolean {
    val length = (encodedBits + Byte.SIZE_BITS - 1) / Byte.SIZE_BITS
    val wellFormed = encoded.size == length && length >= SHA384_LENGTH + saltLength + 2 && encoded.last() == PSS_TRAILER
    if (!wellFormed) return false
    val masked = encoded.copyOfRange(0, length - SHA384_LENGTH - 1)
    val hash = encoded.copyOfRange(masked.size, length - 1)
    val block = masked.xor(mgf1(hash, masked.size)).clearingTop(length, encodedBits)
    val separator = masked.size - saltLength - 1
    val salt = block.copyOfRange(separator + 1, block.size)
    return masked.contentEquals(masked.clearingTop(length, encodedBits)) &&
        block.copyOfRange(0, separator).isZero() &&
        block[separator] == PSS_SEPARATOR &&
        hash.contentEquals(sha384(PSS_PREFIX + sha384(message) + salt))
}

/** MGF1 (RFC 8017, B.2.1) with SHA-384: [length] bytes of mask from [seed]. */
internal fun mgf1(
    seed: ByteArray,
    length: Int,
): ByteArray =
    (0 until (length + SHA384_LENGTH - 1) / SHA384_LENGTH)
        .map { counter -> sha384(seed + counter.toBigEndian()) }
        .fold(ByteArray(0)) { mask, block -> mask + block }
        .copyOf(length)

internal fun ByteArray.xor(other: ByteArray): ByteArray =
    ByteArray(size) {
        (this[it].toInt() xor other[it].toInt()).toByte()
    }

/** A copy with the bits above [encodedBits] of a [length]-byte encoding cleared. */
private fun ByteArray.clearingTop(
    length: Int,
    encodedBits: Int,
): ByteArray {
    val unused = Byte.SIZE_BITS * length - encodedBits
    return copyOf().also { it[0] = (it[0].toInt() and (BYTE_BITS_SET ushr unused)).toByte() }
}

private fun Int.toBigEndian(): ByteArray =
    ByteArray(Int.SIZE_BYTES) { (this ushr ((Int.SIZE_BYTES - 1 - it) * Byte.SIZE_BITS)).toByte() }

private val PSS_PREFIX = ByteArray(PSS_PREFIX_LENGTH)
private const val PSS_PREFIX_LENGTH = 8
private const val PSS_SEPARATOR: Byte = 0x01
private const val PSS_TRAILER: Byte = 0xBC.toByte()
private const val BYTE_BITS_SET = 0xFF
