package com.otusfoss.mail.core.datemodel.domain

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.roundToInt
import kotlin.math.sqrt

/** Turns each row of numbers into another: every output is a weighted sum of the inputs, and a constant. */
internal class LinearLayer(
    private val weights: ByteTable,
    private val constants: FloatArray,
    private val inputs: Int,
) {
    private val outputs get() = weights.rows

    /** Works on [rows] rows, which lie one behind the other in [values]. */
    fun of(
        values: FloatArray,
        rows: Int,
    ): FloatArray {
        val result = FloatArray(rows * outputs)
        val small = ByteArray(inputs)
        repeat(rows) { row ->
            val scale = values.toBytes(row * inputs, small)
            for (i in 0 until outputs) result[row * outputs + i] = weights.dot(i, small) * scale + constants[i]
        }
        return result
    }
}

/** Puts the numbers from [start] on into [target] as bytes; gives what a byte has to be multiplied by. */
private fun FloatArray.toBytes(
    start: Int,
    target: ByteArray,
): Float {
    var most = 0f
    for (i in target.indices) most = maxOf(most, abs(this[start + i]))
    if (most == 0f) {
        target.fill(0)
        return 0f
    }
    val scale = most / Byte.MAX_VALUE
    for (i in target.indices) target[i] = (this[start + i] / scale).roundToInt().toByte()
    return scale
}

/** Brings each row to the same average and spread, then scales it by what training found. */
internal class RowNorm(
    private val factors: FloatArray,
    private val constants: FloatArray,
) {
    fun applyTo(values: FloatArray) {
        val size = factors.size
        for (start in values.indices step size) {
            var sum = 0f
            for (i in 0 until size) sum += values[start + i]
            val average = sum / size
            var squares = 0f
            for (i in 0 until size) squares += (values[start + i] - average).let { it * it }
            val spread = sqrt(squares / size + TINY)
            for (i in 0 until size) {
                values[start + i] = (values[start + i] - average) / spread * factors[i] + constants[i]
            }
        }
    }

    private companion object {
        const val TINY = 1e-12f
    }
}

/** Makes [count] numbers from [start] on positive, with a sum of one. */
internal fun FloatArray.toShares(
    start: Int = 0,
    count: Int = size,
) {
    var most = Float.NEGATIVE_INFINITY
    for (i in start until start + count) most = maxOf(most, this[i])
    var sum = 0f
    for (i in start until start + count) {
        this[i] = exp(this[i] - most)
        sum += this[i]
    }
    for (i in start until start + count) this[i] /= sum
}

/**
 * The curve between a layer's two halves, the Gaussian error linear unit. It is read from a table,
 * because a mail needs it about a million times.
 */
internal object Curve {
    private const val EDGE = 6f
    private const val STEPS = 256
    private val table = steps()

    fun applyTo(values: FloatArray) {
        for (i in values.indices) values[i] = at(values[i])
    }

    private fun at(x: Float): Float {
        if (x >= EDGE || x <= -EDGE) return maxOf(x, 0f)
        val place = (x + EDGE) * STEPS
        val index = place.toInt()
        return table[index] + (table[index + 1] - table[index]) * (place - index)
    }

    /** `x` times the share of a normal distribution below `x`, summed up in small steps. */
    private fun steps(): FloatArray {
        val count = (2 * EDGE * STEPS).toInt() + 2
        val width = 1.0 / STEPS
        var below = 0.0
        return FloatArray(count) { index ->
            val x = -EDGE + index * width
            if (index > 0) below += density(x - width / 2) * width
            (x * below).toFloat()
        }
    }

    private fun density(x: Double): Double = exp(-x * x / 2) / sqrt(2 * PI)
}
