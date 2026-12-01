package com.otusfoss.mail.core.relay.data.crypto

import java.math.BigInteger

/** [ModularArithmetic] with `java.math.BigInteger`. */
internal object BigIntegerArithmetic : ModularArithmetic {
    override fun multiply(
        a: ByteArray,
        b: ByteArray,
        modulus: ByteArray,
    ): ByteArray =
        a
            .natural()
            .multiply(b.natural())
            .mod(modulus.natural())
            .toBytes(modulus.size)

    override fun power(
        base: ByteArray,
        exponent: ByteArray,
        modulus: ByteArray,
    ): ByteArray = base.natural().modPow(exponent.natural(), modulus.natural()).toBytes(modulus.size)

    override fun inverse(
        value: ByteArray,
        modulus: ByteArray,
    ): ByteArray? {
        val number = value.natural()
        val divisor = modulus.natural()
        return number.takeIf { it.gcd(divisor) == BigInteger.ONE }?.modInverse(divisor)?.toBytes(modulus.size)
    }
}

private fun ByteArray.natural(): BigInteger = BigInteger(1, this)

/** This non-negative number as [length] big-endian bytes, without the sign byte Java may add. */
private fun BigInteger.toBytes(length: Int): ByteArray {
    val bytes = toByteArray()
    val start = bytes.size - minOf(bytes.size, length)
    require(bytes.copyOfRange(0, start).isZero()) { "The number does not fit in $length bytes" }
    return ByteArray(length - (bytes.size - start)) + bytes.copyOfRange(start, bytes.size)
}
