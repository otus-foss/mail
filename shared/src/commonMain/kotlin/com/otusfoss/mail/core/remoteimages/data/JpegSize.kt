package com.otusfoss.mail.core.remoteimages.data

/**
 * The frame size of a JPEG, from its first start-of-frame marker (ITU T.81, B.2.2), found by walking
 * the marker segments from the start. Anything a decoder might read differently fails closed: a
 * stuffed `FF 00` or reserved marker between segments, a scan or the end before any frame header, a
 * cut-short or too short segment, or more than [MAX_SEGMENTS] segments gives null.
 */
internal fun jpegSize(bytes: ByteArray): ImageSize? = frameSizeFrom(bytes, JPEG_FIRST_MARKER_AT, MAX_SEGMENTS)

private tailrec fun frameSizeFrom(
    bytes: ByteArray,
    at: Int,
    segmentsLeft: Int,
): ImageSize? {
    val segment = if (segmentsLeft > 0) segmentAt(bytes, at) else null
    return when {
        segment == null -> null
        isStartOfFrame(segment.marker) -> frameSize(bytes, segment)
        else -> frameSizeFrom(bytes, segment.next, segmentsLeft - 1)
    }
}

/** A marker segment: its [marker], where its [body] starts with the length, and its [length]; 0 when it has none. */
private class Segment(
    val marker: Int,
    val body: Int,
    val length: Int,
) {
    val next: Int get() = body + length
}

/**
 * The segment whose marker starts at [at], after any fill bytes; null when there is no marker, the
 * marker is not one a segment may start with, or its length is cut short or too small.
 */
private fun segmentAt(
    bytes: ByteArray,
    at: Int,
): Segment? {
    if (bytes.byteAt(at) != MARKER_PREFIX) return null
    var markerAt = at + 1
    while (bytes.byteAt(markerAt) == MARKER_PREFIX) markerAt++
    val marker = bytes.byteAt(markerAt)?.takeIf(::startsSegment)
    val body = markerAt + 1
    val length =
        when {
            marker == null -> null
            standsAlone(marker) -> 0
            else -> bytes.bigEndian(body, U16)?.toInt()?.takeIf { it >= U16 }
        }
    return if (marker == null || length == null) null else Segment(marker, body, length)
}

/**
 * A frame header: length, sample precision, then the number of lines and of samples per line. The
 * segment's own length must cover what is read, so a short one cannot borrow the next segment's bytes.
 */
private fun frameSize(
    bytes: ByteArray,
    segment: Segment,
): ImageSize? =
    if (segment.length < SOF_MIN_LENGTH) {
        null
    } else {
        sizeOrNull(
            width = bytes.bigEndian(segment.body + SOF_HEIGHT_OFFSET + U16, U16),
            height = bytes.bigEndian(segment.body + SOF_HEIGHT_OFFSET, U16),
        )
    }

/**
 * Whether [marker] may start a segment before the scan: TEM, or `C0` to `FE` other than SOI, SOS,
 * and EOI. `00` is a stuffed byte and `02` to `BF` are reserved; a decoder skips them as garbage while
 * a walk would read them as segments, so the two would disagree about where the frame header is.
 */
private fun startsSegment(marker: Int): Boolean =
    marker == TEM || (marker in SOF0..LAST_MARKER && marker != SOI && marker != SOS && marker != EOI)

/** SOF0 to SOF15, without DHT, JPG, and DAC, which share the range. */
private fun isStartOfFrame(marker: Int): Boolean =
    marker in SOF0..SOF15 && marker != DHT && marker != JPG && marker != DAC

/** Markers that stand alone, with no length field: TEM and the restart markers. */
private fun standsAlone(marker: Int): Boolean = marker == TEM || marker in RST0..RST7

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
private const val LAST_MARKER = 0xFE
private const val SOF_HEIGHT_OFFSET = 3

/** Length, precision, lines, samples per line, and the component count. */
private const val SOF_MIN_LENGTH = 8

/** Enough for any real JPEG: APPn, quantization, and Huffman tables come in a few dozen segments. */
private const val MAX_SEGMENTS = 256
private const val U16 = 2
