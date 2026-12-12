package com.otusfoss.mail.core.relay.data.crypto

/**
 * The modular arithmetic the client side of blind RSA needs, on unsigned big-endian integers. Each
 * result is as long as the modulus, padded with leading zeros.
 */
internal interface ModularArithmetic {
    /** `a * b mod modulus`. */
    fun multiply(
        a: ByteArray,
        b: ByteArray,
        modulus: ByteArray,
    ): ByteArray

    /** `base ^ exponent mod modulus`. */
    fun power(
        base: ByteArray,
        exponent: ByteArray,
        modulus: ByteArray,
    ): ByteArray

    /** The `x` with `value * x mod modulus == 1`, or null when [value] and [modulus] share a factor. */
    fun inverse(
        value: ByteArray,
        modulus: ByteArray,
    ): ByteArray?
}

/** Whether this unsigned big-endian integer is less than [other], whatever leading zeros either has. */
internal fun ByteArray.unsignedLessThan(other: ByteArray): Boolean {
    val left = withoutLeadingZeros()
    val right = other.withoutLeadingZeros()
    if (left.size != right.size) return left.size < right.size
    val differing = left.indices.firstOrNull { left[it] != right[it] }
    return differing != null && left[differing].toUByte() < right[differing].toUByte()
}

/** Whether every byte is zero. */
internal fun ByteArray.isZero(): Boolean = all { it == 0.toByte() }

/** This unsigned big-endian integer without its leading zero bytes. */
internal fun ByteArray.withoutLeadingZeros(): ByteArray =
    copyOfRange(indexOfFirst { it != 0.toByte() }.takeIf { it >= 0 } ?: size, size)
