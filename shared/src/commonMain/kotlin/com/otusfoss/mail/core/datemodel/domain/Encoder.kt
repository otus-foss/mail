package com.otusfoss.mail.core.datemodel.domain

import kotlin.math.sqrt

/** How large each part of a model is. */
internal class ModelSize(
    val width: Int,
    val heads: Int,
    val inner: Int,
    val layers: Int,
    val places: Int,
)

/**
 * The network: it starts from a row of numbers per piece and lets each layer mix in what stands
 * around it, so that the row of a day comes to say what the day is for.
 */
internal class Encoder(
    file: ModelBytes,
    pieces: Int,
    size: ModelSize,
) {
    private val width = size.width
    private val words = file.table(pieces, width)
    private val order = file.table(size.places, width)
    private val norm = file.norm(width)
    private val layers = List(size.layers) { EncoderLayer(file, size) }

    /** One row per piece of [ids], one behind the other. */
    fun read(ids: IntArray): FloatArray {
        val rows = FloatArray(ids.size * width)
        ids.forEachIndexed { place, id ->
            words.addRow(id, rows, place * width)
            order.addRow(place, rows, place * width)
        }
        norm.applyTo(rows)
        return layers.fold(rows) { read, layer -> layer.read(read, ids.size) }
    }
}

private class EncoderLayer(
    file: ModelBytes,
    size: ModelSize,
) {
    private val around = Attention(file, size)
    private val aroundNorm = file.norm(size.width)
    private val widen = file.linear(size.width, size.inner)
    private val narrow = file.linear(size.inner, size.width)
    private val norm = file.norm(size.width)

    fun read(
        rows: FloatArray,
        count: Int,
    ): FloatArray {
        val seen = around.read(rows, count).also { it.add(rows) }
        aroundNorm.applyTo(seen)
        val inner = widen.of(seen, count).also(Curve::applyTo)
        return narrow.of(inner, count).also {
            it.add(seen)
            norm.applyTo(it)
        }
    }
}

/** Gives each piece a mix of all pieces, more of those that matter to it. Each head mixes by its own measure. */
private class Attention(
    file: ModelBytes,
    private val size: ModelSize,
) {
    private val asks = file.linear(size.width, size.width)
    private val answers = file.linear(size.width, size.width)
    private val says = file.linear(size.width, size.width)
    private val result = file.linear(size.width, size.width)

    fun read(
        rows: FloatArray,
        count: Int,
    ): FloatArray {
        val asked = asks.of(rows, count)
        val answered = answers.of(rows, count)
        val said = says.of(rows, count)
        val mixed = FloatArray(rows.size)
        val part = size.width / size.heads
        val scale = 1 / sqrt(part.toFloat())
        val shares = FloatArray(count)
        repeat(size.heads) { head ->
            repeat(count) { row ->
                val at = row * size.width + head * part
                for (other in 0 until count) {
                    shares[other] = asked.dot(at, answered, other * size.width + head * part, part) * scale
                }
                shares.toShares()
                for (other in 0 until count) {
                    mixed.addTimes(at, said, other * size.width + head * part, part, shares[other])
                }
            }
        }
        return result.of(mixed, count)
    }
}

internal fun ModelBytes.linear(
    inputs: Int,
    outputs: Int,
): LinearLayer = LinearLayer(table(outputs, inputs), floats(outputs), inputs)

private fun ModelBytes.norm(size: Int): RowNorm = RowNorm(floats(size), floats(size))

private fun FloatArray.add(other: FloatArray) {
    for (i in indices) this[i] += other[i]
}

private fun FloatArray.dot(
    at: Int,
    other: FloatArray,
    otherAt: Int,
    count: Int,
): Float {
    var sum = 0f
    for (i in 0 until count) sum += this[at + i] * other[otherAt + i]
    return sum
}

private fun FloatArray.addTimes(
    at: Int,
    other: FloatArray,
    otherAt: Int,
    count: Int,
    factor: Float,
) {
    for (i in 0 until count) this[at + i] += other[otherAt + i] * factor
}
