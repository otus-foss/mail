package com.otusfoss.mail.core.remoteimages.data

/** The [count] bytes at [at] as an unsigned big-endian number, or null when they run past the end. */
internal fun ByteArray.bigEndian(
    at: Int,
    count: Int,
): Long? =
    if (at < 0 || count > size - at) {
        null
    } else {
        (at until at + count).fold(0L) { value, index -> (value shl BYTE_BITS) or unsignedAt(index) }
    }

/** The [count] bytes at [at] as an unsigned little-endian number, or null when they run past the end. */
internal fun ByteArray.littleEndian(
    at: Int,
    count: Int,
): Long? =
    if (at < 0 || count > size - at) {
        null
    } else {
        (at until at + count).reversed().fold(0L) { value, index -> (value shl BYTE_BITS) or unsignedAt(index) }
    }

/** The byte at [at], unsigned, or null past the end. */
internal fun ByteArray.byteAt(at: Int): Int? = if (at in indices) unsignedAt(at).toInt() else null

/**
 * Whether the bytes at [at] are [signature], read as one byte per character (Latin-1), so binary
 * signatures can be written as text such as `"\u0089PNG"`.
 */
internal fun ByteArray.matchesAt(
    at: Int,
    signature: String,
): Boolean =
    at >= 0 &&
        signature.length <= size - at &&
        signature.indices.all { unsignedAt(at + it).toInt() == signature[it].code }

/** The [count] bytes at [at] as Latin-1 text, such as a box or chunk name, or null past the end. */
internal fun ByteArray.latin1At(
    at: Int,
    count: Int,
): String? =
    if (at < 0 || count > size - at) {
        null
    } else {
        (at until at + count).map { unsignedAt(it).toInt().toChar() }.joinToString("")
    }

private fun ByteArray.unsignedAt(index: Int): Long = (this[index].toLong() and BYTE_MASK)

private const val BYTE_BITS = 8
private const val BYTE_MASK = 0xFFL
