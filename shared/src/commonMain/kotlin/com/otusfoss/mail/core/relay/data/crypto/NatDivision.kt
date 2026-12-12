package com.otusfoss.mail.core.relay.data.crypto

/** The quotient and remainder of dividing by [divisor], which must not be zero (Knuth, TAOCP 4.3.1 D). */
internal fun Nat.divRem(divisor: Nat): Pair<Nat, Nat> {
    require(!divisor.isZero) { "Division by zero" }
    return when {
        this < divisor -> Nat.ZERO to this
        divisor.limbs.size == 1 -> divRemLimb(divisor.limbs[0].unsigned())
        else -> divRemLong(divisor)
    }
}

internal operator fun Nat.rem(modulus: Nat): Nat = divRem(modulus).second

private fun Nat.divRemLimb(divisor: Long): Pair<Nat, Nat> {
    val quotient = IntArray(limbs.size)
    var remainder = 0L
    for (index in limbs.indices.reversed()) {
        val current = ((remainder shl LIMB_BITS) or limbs[index].unsigned()).toULong()
        quotient[index] = (current / divisor.toULong()).toInt()
        remainder = (current % divisor.toULong()).toLong()
    }
    return Nat.normalized(quotient) to Nat.normalized(intArrayOf(remainder.toInt()))
}

/** Algorithm D for a divisor of two or more limbs, after Hacker's Delight's `divmnu`. */
private fun Nat.divRemLong(divisor: Nat): Pair<Nat, Nat> {
    val size = divisor.limbs.size
    val shift = divisor.limbs.last().countLeadingZeroBits()
    val top = divisor.limbs.shifted(shift, size)
    val rest = limbs.shifted(shift, limbs.size + 1)
    val quotient = IntArray(limbs.size - size + 1)
    for (step in quotient.indices.reversed()) {
        val digit = estimate(rest, top, step)
        quotient[step] = subtractMultiple(rest, top, step, digit)
    }
    val remainder = IntArray(size) { index -> rest.shiftedBack(index, shift) }
    return Nat.normalized(quotient) to Nat.normalized(remainder)
}

/** The quotient digit at [step], at most one too large. */
private fun estimate(
    rest: IntArray,
    top: IntArray,
    step: Int,
): ULong {
    val size = top.size
    val high = top[size - 1].toUInt().toULong()
    val next = top[size - 2].toUInt().toULong()
    val numerator = (rest[step + size].toUInt().toULong() shl LIMB_BITS) or rest[step + size - 1].toUInt().toULong()
    var digit = numerator / high
    var remainder = numerator % high
    while (digit >= BASE || digit * next > (remainder shl LIMB_BITS) + rest[step + size - 2].toUInt()) {
        digit--
        remainder += high
        if (remainder >= BASE) break
    }
    return digit
}

/** Subtracts [digit] times [top] from [rest] at [step], adding it back once if that went below zero. */
private fun subtractMultiple(
    rest: IntArray,
    top: IntArray,
    step: Int,
    digit: ULong,
): Int {
    var borrow = 0L
    for (index in top.indices) {
        val product = digit * top[index].toUInt().toULong()
        val total = rest[index + step].unsigned() - borrow - (product and LOW).toLong()
        rest[index + step] = total.toInt()
        borrow = (product shr LIMB_BITS).toLong() - (total shr LIMB_BITS)
    }
    val total = rest[step + top.size].unsigned() - borrow
    rest[step + top.size] = total.toInt()
    if (total >= 0) return digit.toInt()
    var carry = 0L
    for (index in top.indices) {
        val sum = rest[index + step].unsigned() + top[index].unsigned() + carry
        rest[index + step] = sum.toInt()
        carry = sum ushr LIMB_BITS
    }
    rest[step + top.size] += carry.toInt()
    return (digit - 1u).toInt()
}

/** These limbs shifted left by [shift] bits, under 32, into [size] limbs. */
private fun IntArray.shifted(
    shift: Int,
    size: Int,
): IntArray =
    IntArray(size) { index ->
        val low = if (index < this.size) this[index] shl shift else 0
        val carried = if (shift == 0 || index == 0 || index > this.size) 0 else this[index - 1] ushr (LIMB_BITS - shift)
        low or carried
    }

/** Limb [index] of these limbs shifted right by [shift] bits, under 32. */
private fun IntArray.shiftedBack(
    index: Int,
    shift: Int,
): Int {
    val carried = if (shift == 0) 0 else this[index + 1] shl (LIMB_BITS - shift)
    return (this[index] ushr shift) or carried
}

private val BASE = 1uL shl LIMB_BITS
private const val LOW = 0xFFFF_FFFFuL
