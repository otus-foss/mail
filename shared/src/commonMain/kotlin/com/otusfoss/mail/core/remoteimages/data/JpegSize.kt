package com.otusfoss.mail.core.remoteimages.data

/**
 * The frame size of a JPEG, from its first start-of-frame marker (ITU T.81, B.2.2), found by walking
 * the marker segments from the start. A scan or the end before any frame header, a cut-short
 * segment, or more than [MAX_SEGMENTS] segments gives null.
 */
internal fun jpegSize(bytes: ByteArray): ImageSize? =
    generateSequence(segmentAt(bytes, JPEG_FIRST_MARKER_AT)) { segmentAt(bytes, it.next) }
        .take(MAX_SEGMENTS)
        .firstOrNull { isStartOfFrame(it.marker) }
        ?.let { frameSize(bytes, it.body) }

/** A marker segment: its [marker], where its [body] starts with the length, and where the [next] one starts. */
private class Segment(
    val marker: Int,
    val body: Int,
    val next: Int,
)

/**
 * The segment whose marker starts at [at], after any fill bytes; null when there is no marker, the
 * length is cut short or too small, or the marker starts the scan or ends the image.
 */
private fun segmentAt(
    bytes: ByteArray,
    at: Int,
): Segment? {
    val markerAt =
        at
            .takeIf { bytes.byteAt(it) == MARKER_PREFIX }
            ?.let {
                generateSequence(it) { position -> position + 1 }.first { position ->
                    bytes.byteAt(position) !=
                        MARKER_PREFIX
                }
            }
            ?: return null
    val marker = bytes.byteAt(markerAt)?.takeIf { it != SOS && it != EOI }
    val body = markerAt + 1
    val length =
        when {
            marker == null -> null
            hasNoLength(marker) -> 0
            else -> bytes.bigEndian(body, U16)?.toInt()?.takeIf { it >= U16 }
        }
    return if (marker == null || length == null) null else Segment(marker, body, body + length)
}

/** A frame header: length, sample precision, then the number of lines and of samples per line. */
private fun frameSize(
    bytes: ByteArray,
    at: Int,
): ImageSize? =
    sizeOrNull(
        width = bytes.bigEndian(at + SOF_HEIGHT_OFFSET + U16, U16),
        height = bytes.bigEndian(at + SOF_HEIGHT_OFFSET, U16),
    )

/** SOF0 to SOF15, without DHT, JPG, and DAC, which share the range. */
private fun isStartOfFrame(marker: Int): Boolean =
    marker in SOF0..SOF15 && marker != DHT && marker != JPG && marker != DAC

/** Markers that stand alone, with no length field: SOI, TEM, and the restart markers. */
private fun hasNoLength(marker: Int): Boolean = marker == SOI || marker == TEM || marker in RST0..RST7

private const val MARKER_PREFIX = 0xFF
private const val JPEG_FIRST_MARKER_AT = 2
private const val SOI = 0xD8
private const val EOI = 0xD9
private const val SOS = 0xDA
private const val TEM = 0x01
private const val RST0 = 0xD0
private const val RST7 = 0xD7
private const val SOF0 = 0xC0
private const val SOF15 = 0xCF
private const val DHT = 0xC4
private const val JPG = 0xC8
private const val DAC = 0xCC
private const val SOF_HEIGHT_OFFSET = 3

/** Enough for any real JPEG: APPn, quantization, and Huffman tables come in a few dozen segments. */
private const val MAX_SEGMENTS = 256
private const val U16 = 2
