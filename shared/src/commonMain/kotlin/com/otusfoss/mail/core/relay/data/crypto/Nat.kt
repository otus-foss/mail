package com.otusfoss.mail.core.relay.data.crypto

/**
 * A natural number of any size, for blind RSA on platforms without a big integer type. [limbs] hold
 * 32 bits each, least significant first, with no zero limb at the top, so zero has none. Immutable.
 */
internal class Nat private constructor(
    internal val limbs: IntArray,
) : Comparable<Nat> {
    val isZero: Boolean get() = limbs.isEmpty()

    val bitLength: Int
        get() = if (isZero) 0 else (limbs.size - 1) * LIMB_BITS + (LIMB_BITS - limbs.last().countLeadingZeroBits())

    /** Whether bit [index], counted from the least significant, is set. */
    fun testBit(index: Int): Boolean {
        val limb = index / LIMB_BITS
        return limb < limbs.size && (limbs[limb] ushr (index % LIMB_BITS)) and 1 == 1
    }

    /** This number as [length] big-endian bytes; it must fit. */
    fun toBytes(length: Int): ByteArray {
        require(bitLength <= length * Byte.SIZE_BITS) { "The number does not fit in $length bytes" }
        return ByteArray(length) { position ->
            val byte = length - 1 - position
            limbAt(byte / LIMB_BYTES).ushr((byte % LIMB_BYTES) * Byte.SIZE_BITS).toByte()
        }
    }

    operator fun plus(other: Nat): Nat {
        val sum = IntArray(maxOf(limbs.size, other.limbs.size) + 1)
        var carry = 0L
        for (index in 0 until sum.size - 1) {
            val total = limbAt(index).unsigned() + other.limbAt(index).unsigned() + carry
            sum[index] = total.toInt()
            carry = total ushr LIMB_BITS
        }
        sum[sum.size - 1] = carry.toInt()
        return normalized(sum)
    }

    /** This number less [other], which must not be greater. */
    operator fun minus(other: Nat): Nat {
        require(this >= other) { "A natural number cannot go below zero" }
        val difference = IntArray(limbs.size)
        var borrow = 0L
        for (index in limbs.indices) {
            val total = limbs[index].unsigned() - other.limbAt(index).unsigned() - borrow
            difference[index] = total.toInt()
            borrow = if (total < 0) 1 else 0
        }
        return normalized(difference)
    }

    operator fun times(other: Nat): Nat {
        if (isZero || other.isZero) return ZERO
        val product = IntArray(limbs.size + other.limbs.size)
        for (left in limbs.indices) {
            var carry = 0uL
            val factor = limbs[left].toUInt().toULong()
            for (right in other.limbs.indices) {
                val total = factor * other.limbs[right].toUInt().toULong() + product[left + right].toUInt() + carry
                product[left + right] = total.toInt()
                carry = total shr LIMB_BITS
            }
            product[left + other.limbs.size] = carry.toInt()
        }
        return normalized(product)
    }

    override fun compareTo(other: Nat): Int {
        if (limbs.size != other.limbs.size) return limbs.size.compareTo(other.limbs.size)
        val top = limbs.indices.lastOrNull { limbs[it] != other.limbs[it] }
        return if (top == null) 0 else limbs[top].toUInt().compareTo(other.limbs[top].toUInt())
    }

    override fun equals(other: Any?): Boolean = other is Nat && limbs.contentEquals(other.limbs)

    override fun hashCode(): Int = limbs.contentHashCode()

    /** Only the size, as these numbers include secret blinds. */
    override fun toString(): String = "Nat($bitLength bits)"

    internal fun limbAt(index: Int): Int = if (index < limbs.size) limbs[index] else 0

    companion object {
        val ZERO = Nat(IntArray(0))
        val ONE = Nat(intArrayOf(1))

        /** The number [bytes] spell, unsigned and big-endian; leading zero bytes are allowed. */
        fun of(bytes: ByteArray): Nat =
            normalized(
                IntArray((bytes.size + LIMB_BYTES - 1) / LIMB_BYTES) { limb ->
                    (0 until LIMB_BYTES).fold(0) { value, shift ->
                        val position = bytes.size - 1 - limb * LIMB_BYTES - shift
                        val byte = if (position >= 0) bytes[position].toInt() and BYTE_MASK else 0
                        value or (byte shl (shift * Byte.SIZE_BITS))
                    }
                },
            )

        /** A number from limbs, least significant first, dropping zero limbs at the top. */
        internal fun normalized(limbs: IntArray): Nat {
            val used = limbs.indexOfLast { it != 0 } + 1
            return Nat(if (used == limbs.size) limbs else limbs.copyOf(used))
        }
    }
}

internal const val LIMB_BITS = 32
private const val LIMB_BYTES = 4
private const val BYTE_MASK = 0xFF
private const val LIMB_MASK = 0xFFFF_FFFFL

internal fun Int.unsigned(): Long = toLong() and LIMB_MASK
