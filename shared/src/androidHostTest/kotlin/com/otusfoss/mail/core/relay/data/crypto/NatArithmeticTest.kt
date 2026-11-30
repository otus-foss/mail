package com.otusfoss.mail.core.relay.data.crypto

import java.math.BigInteger
import kotlin.random.Random
import kotlin.random.asJavaRandom
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** The pure-Kotlin numbers iOS uses, checked against `java.math.BigInteger` on random inputs. */
class NatArithmeticTest {
    private val random = Random(2026)

    @Test
    fun convertsBytesBothWays() =
        repeat(2_000) {
            val bytes = randomBytes(random.nextInt(0, 300)).withLeadingZeros()
            val nat = Nat.of(bytes)

            assertEquals(bytes.big(), nat.big(), bytes.toHexString())
            assertEquals(bytes.big().bitLength(), nat.bitLength)
            assertContentEquals(bytes, nat.toBytes(bytes.size))
            assertContentEquals(ByteArray(3) + bytes, nat.toBytes(bytes.size + 3))
        }

    @Test
    fun addsSubtractsMultipliesAndCompares() =
        repeat(2_000) {
            val a = Nat.of(randomBytes(random.nextInt(0, 300)))
            val b = Nat.of(randomBytes(random.nextInt(0, 300)))
            val (larger, smaller) = if (a >= b) a to b else b to a

            assertEquals(a.big().add(b.big()), (a + b).big())
            assertEquals(larger.big().subtract(smaller.big()), (larger - smaller).big())
            assertEquals(a.big().multiply(b.big()), (a * b).big())
            assertEquals(a.big().compareTo(b.big()), a.compareTo(b))
        }

    @Test
    fun dividesWithRemainder() =
        repeat(4_000) {
            val dividend = Nat.of(randomBytes(random.nextInt(0, 520)))
            val divisor = Nat.of(randomBytes(random.nextInt(1, 260)).withTopBits()).takeUnless { it.isZero } ?: Nat.ONE
            val (quotient, remainder) = dividend.divRem(divisor)
            val expected = dividend.big().divideAndRemainder(divisor.big())

            assertEquals(expected[0], quotient.big(), "${dividend.big()} / ${divisor.big()}")
            assertEquals(expected[1], remainder.big())
        }

    @Test
    fun dividesTheCasesThatNeedACorrectionOrAddBack() =
        listOf(
            // Hacker's Delight, divmnu64: the subtracted product cannot be treated as signed.
            "7fffffff800000000000000000000000" to "800000000000000000000001",
            "7fffffff8000000000000000" to "8000000000000001",
            // Adding back is required.
            "00000000800000000000000000000003" to "200000000000000000000001",
            "00008000000000000000fffe00000000" to "00008000000000000000ffff",
            // The dividend's top limb equals the divisor's, so the first estimate is the base itself.
            "ffffffffffffffff00000000" to "ffffffffffffffff",
            "80000000ffffffffffffffff" to "80000000ffffffff",
            "fffffffe00000001fffffffe00000001" to "ffffffffffffffff",
        ).forEach { (dividend, divisor) ->
            checkDivision(Nat.of(dividend.hexToByteArray()), Nat.of(divisor.hexToByteArray()))
        }

    @Test
    fun dividesNumbersMadeOfEdgeLimbs() =
        repeat(20_000) {
            val dividend = edgeLimbs(random.nextInt(1, 9))
            val divisor = Nat.of(edgeLimbs(random.nextInt(1, 6))).takeUnless { it.isZero } ?: Nat.ONE
            checkDivision(Nat.of(dividend), divisor)
        }

    @Test
    fun multipliesModuloRsaSizedModuli() =
        repeat(3_000) {
            val modulus = randomModulus()
            val a = randomBytes(256).big().mod(modulus.big()).bytes(256)
            val b = randomBytes(256).big().mod(modulus.big()).bytes(256)

            assertContentEquals(
                a
                    .big()
                    .multiply(b.big())
                    .mod(modulus.big())
                    .bytes(256),
                NatArithmetic.multiply(a, b, modulus),
            )
        }

    @Test
    fun raisesToThePublicExponent() =
        repeat(1_000) {
            val modulus = randomModulus()
            val base = randomBytes(256)
            val exponent = if (it % 2 == 0) byteArrayOf(1, 0, 1) else randomBytes(random.nextInt(1, 5))

            assertContentEquals(
                base.big().modPow(exponent.big(), modulus.big()).bytes(256),
                NatArithmetic.power(base, exponent, modulus),
            )
        }

    @Test
    fun raisesToFullSizeExponents() =
        repeat(60) {
            val modulus = randomModulus()
            val base = randomBytes(256)
            val exponent = randomBytes(256)

            assertContentEquals(
                base.big().modPow(exponent.big(), modulus.big()).bytes(256),
                NatArithmetic.power(base, exponent, modulus),
            )
        }

    @Test
    fun invertsModuloOddModuli() =
        repeat(2_000) {
            val modulus = randomModulus()
            val value = randomBytes(random.nextInt(1, 257))
            val expected = runCatching { value.big().modInverse(modulus.big()) }.getOrNull()

            assertEquals(expected?.bytes(256)?.toList(), NatArithmetic.inverse(value, modulus)?.toList())
            assertEquals(expected?.bytes(256)?.toList(), BigIntegerArithmetic.inverse(value, modulus)?.toList())
        }

    @Test
    fun findsNoInverseForASharedFactor() {
        val modulus = BigInteger.valueOf(3).multiply(BigInteger(2040, random.asJavaRandom()).nextProbablePrime())
        val multiple = BigInteger.valueOf(3).multiply(BigInteger(1000, random.asJavaRandom()))

        assertNull(NatArithmetic.inverse(multiple.bytes(256), modulus.bytes(256)))
        assertNull(NatArithmetic.inverse(ByteArray(256), modulus.bytes(256)))
        assertNull(BigIntegerArithmetic.inverse(multiple.bytes(256), modulus.bytes(256)))
    }

    @Test
    fun agreesWithBigIntegerArithmetic() =
        repeat(300) {
            val modulus = randomModulus()
            val a = randomBytes(256).big().mod(modulus.big()).bytes(256)
            val b = randomBytes(200)

            assertContentEquals(BigIntegerArithmetic.multiply(a, b, modulus), NatArithmetic.multiply(a, b, modulus))
            assertContentEquals(
                BigIntegerArithmetic.power(a, b.copyOf(3), modulus),
                NatArithmetic.power(a, b.copyOf(3), modulus),
            )
        }

    private fun checkDivision(
        dividend: Nat,
        divisor: Nat,
    ) {
        val (quotient, remainder) = dividend.divRem(divisor)
        val expected = dividend.big().divideAndRemainder(divisor.big())

        assertEquals(expected[0], quotient.big(), "${dividend.big().toString(16)} / ${divisor.big().toString(16)}")
        assertEquals(expected[1], remainder.big())
    }

    /** [count] limbs, each zero, one, or next to a power of two, where the corrections of Algorithm D happen. */
    private fun edgeLimbs(count: Int): ByteArray =
        ByteArray(count * 4).also { bytes ->
            repeat(count) { limb ->
                val value = listOf(0, 1, 0x7fffffff, Int.MIN_VALUE, -1, -2, random.nextInt()).random(random)
                (0 until 4).forEach { bytes[limb * 4 + it] = (value ushr (24 - 8 * it)).toByte() }
            }
        }

    /** A random odd 2048-bit modulus with its top bit set, like an RSA key's. */
    private fun randomModulus(): ByteArray =
        randomBytes(256).also {
            it[0] = (it[0].toInt() or 0x80).toByte()
            it[255] = (it[255].toInt() or 1).toByte()
        }

    private fun randomBytes(size: Int): ByteArray = random.nextBytes(size)

    /** Sometimes zeros a run of leading bytes, and sometimes whole limbs inside, to reach the edge cases. */
    private fun ByteArray.withLeadingZeros(): ByteArray =
        copyOf().also { bytes ->
            if (random.nextBoolean()) bytes.fill(0, 0, random.nextInt(0, bytes.size + 1))
            if (bytes.size > 8 && random.nextInt(4) == 0) bytes.fill(0, bytes.size / 2, bytes.size / 2 + 4)
        }

    /** Sometimes sets or clears the top bits, so normalization shifts of 0 and 31 both occur. */
    private fun ByteArray.withTopBits(): ByteArray =
        copyOf().also { bytes ->
            if (bytes.isEmpty()) return@also
            when (random.nextInt(3)) {
                0 -> bytes[0] = (bytes[0].toInt() or 0x80).toByte()
                1 -> bytes[0] = 1
                else -> Unit
            }
        }

    private fun ByteArray.big(): BigInteger = BigInteger(1, this)

    private fun Nat.big(): BigInteger = BigInteger(1, toBytes((bitLength + 7) / 8))

    private fun BigInteger.bytes(length: Int): ByteArray =
        toByteArray().takeLast(length).toByteArray().let {
            ByteArray(length - it.size) +
                it
        }
}
