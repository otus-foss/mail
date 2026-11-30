package com.otusfoss.mail.core.relay.data.crypto

/**
 * [ModularArithmetic] in pure Kotlin, for iOS, which has no big integer type. Not constant-time:
 * see [inverse] for how blind RSA keeps its secret blind from the variable-time steps.
 */
internal object NatArithmetic : ModularArithmetic {
    override fun multiply(
        a: ByteArray,
        b: ByteArray,
        modulus: ByteArray,
    ): ByteArray = Nat.of(a).timesMod(Nat.of(b), Nat.of(modulus)).toBytes(modulus.size)

    override fun power(
        base: ByteArray,
        exponent: ByteArray,
        modulus: ByteArray,
    ): ByteArray = Nat.of(base).powMod(Nat.of(exponent), Nat.of(modulus)).toBytes(modulus.size)

    /** Extended Euclid, whose running time depends on [value]; callers blind secrets first. */
    override fun inverse(
        value: ByteArray,
        modulus: ByteArray,
    ): ByteArray? = Nat.of(value).inverseMod(Nat.of(modulus))?.toBytes(modulus.size)
}

internal fun Nat.timesMod(
    other: Nat,
    modulus: Nat,
): Nat = (this * other) % modulus

/** This number to the [exponent], mod [modulus], by left-to-right square and multiply. */
internal fun Nat.powMod(
    exponent: Nat,
    modulus: Nat,
): Nat {
    val base = this % modulus
    return (exponent.bitLength - 1 downTo 0).fold(Nat.ONE % modulus) { result, bit ->
        val squared = result.timesMod(result, modulus)
        if (exponent.testBit(bit)) squared.timesMod(base, modulus) else squared
    }
}

/** The inverse of this number mod [modulus], or null when they share a factor. */
internal fun Nat.inverseMod(modulus: Nat): Nat? {
    // Invariant: coefficient * this == remainder (mod modulus), for both pairs.
    var previous = modulus
    var current = this % modulus
    var previousCoefficient = Nat.ZERO
    var coefficient = Nat.ONE
    while (!current.isZero) {
        val (quotient, remainder) = previous.divRem(current)
        val next = previousCoefficient.minusMod(quotient.timesMod(coefficient, modulus), modulus)
        previous = current
        current = remainder
        previousCoefficient = coefficient
        coefficient = next
    }
    return previousCoefficient.takeIf { previous == Nat.ONE }
}

/** This number less [other], mod [modulus]; both must already be below it. */
private fun Nat.minusMod(
    other: Nat,
    modulus: Nat,
): Nat = if (this >= other) this - other else this + modulus - other
