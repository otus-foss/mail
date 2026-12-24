package com.otusfoss.mail.core.datemodel.domain

/** Reads a model file from its start: whole numbers and fractions in little-endian order, and byte tables. */
internal class ModelBytes(
    private val bytes: ByteArray,
) {
    private var at = 0

    val isRead: Boolean get() = at == bytes.size

    fun int(): Int = (0 until Int.SIZE_BYTES).fold(0) { sum, i -> sum or (byte() shl (i * Byte.SIZE_BITS)) }

    fun float(): Float = Float.fromBits(int())

    fun floats(count: Int): FloatArray = FloatArray(count) { float() }

    /** A text of at most 255 bytes, its length first. */
    fun text(): String {
        val length = byte()
        at += length
        requireRead()
        return bytes.decodeToString(at - length, at)
    }

    /** A table of [rows] times [columns] bytes, each row with the number its bytes are multiplied by. */
    fun table(
        rows: Int,
        columns: Int,
    ): ByteTable {
        val scales = floats(rows)
        val start = at
        at += rows * columns
        requireRead()
        return ByteTable(bytes, start, columns, scales)
    }

    private fun byte(): Int {
        at++
        requireRead()
        return bytes[at - 1].toInt() and BYTE
    }

    private fun requireRead() = require(at <= bytes.size) { "The model file ends early" }

    private companion object {
        const val BYTE = 0xFF
    }
}

/**
 * Numbers kept as one byte each. They stay in [bytes], the whole file, from [start] on, so the
 * model takes no more memory than its file.
 */
internal class ByteTable(
    private val bytes: ByteArray,
    private val start: Int,
    private val columns: Int,
    private val scales: FloatArray,
) {
    val rows: Int get() = scales.size

    /** Adds [row] to [target] from [offset] on. */
    fun addRow(
        row: Int,
        target: FloatArray,
        offset: Int,
    ) {
        val from = start + row * columns
        val scale = scales[row]
        for (i in 0 until columns) target[offset + i] += bytes[from + i] * scale
    }

    /** [row] times [other], a vector of bytes. A plain loop, which Android turns into one instruction. */
    fun dot(
        row: Int,
        other: ByteArray,
    ): Float {
        val from = start + row * columns
        val table = bytes
        var sum = 0
        for (i in 0 until columns) sum += table[from + i] * other[i]
        return sum * scales[row]
    }
}
