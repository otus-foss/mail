package com.otusfoss.mail.feature.compose.domain

/**
 * Copies the chunks of a PNG [image] that draw it, up to its end chunk: the critical ones, whose
 * type starts with a capital, and those for color, transparency, size, and animation. Text, EXIF,
 * time, content credentials, and unknown chunks go. A file cut off inside a chunk ends there: that
 * chunk's start stays when the chunk would.
 */
internal fun pngWithoutMetadata(image: ImageBytes): ByteArray {
    val kept = mutableListOf(image.slice(0, PNG_SIGNATURE_BYTES))
    var at = PNG_SIGNATURE_BYTES
    var type = ""
    while (type != PNG_END && at + PNG_CHUNK_HEADER <= image.size) {
        type = image.text(at + INT_BYTES, CHUNK_TYPE_BYTES)
        val end = (at + PNG_CHUNK_OVERHEAD + image.u32(at)).coerceAtMost(image.size.toLong()).toInt()
        if (type.firstOrNull()?.isUpperCase() == true || type in PNG_DRAWS) kept += image.slice(at, end)
        at = end
    }
    return joined(kept)
}

/**
 * Copies the chunks of a WebP [image], read little-endian, that draw it, clears the EXIF and XMP
 * flags in an extended header, and sizes the file again. EXIF, XMP, content credentials, and
 * unknown chunks go. A file cut off inside a chunk ends there.
 */
internal fun webpWithoutMetadata(image: ImageBytes): ByteArray {
    val kept = mutableListOf<ByteArray>()
    var at = WEBP_HEADER_BYTES
    while (at + WEBP_CHUNK_HEADER <= image.size) {
        val size = image.u32(at + CHUNK_TYPE_BYTES)
        // Chunks are padded to an even length; the last one may lack its padding byte, and a file
        // cut off inside a chunk ends there.
        val end = minOf(at + WEBP_CHUNK_HEADER + size + size % 2, image.size.toLong()).toInt()
        val chunk = image.slice(at, end)
        val type = image.text(at, CHUNK_TYPE_BYTES)
        if (type == "VP8X" && chunk.size > WEBP_CHUNK_HEADER) {
            chunk[WEBP_CHUNK_HEADER] = chunk[WEBP_CHUNK_HEADER].withoutMetadataFlags()
        }
        if (type in WEBP_DRAWS) kept += chunk
        at = end
    }
    val body = joined(kept)
    return RIFF.encodeToByteArray() + littleEndian(body.size + WEBP.length) + WEBP.encodeToByteArray() + body
}

private fun Byte.withoutMetadataFlags(): Byte = (toInt() and NO_METADATA_FLAGS).toByte()

internal const val PNG_SIGNATURE_BYTES = 8
internal const val RIFF = "RIFF"
internal const val WEBP = "WEBP"

/** Length, type, and checksum around a chunk's data. */
private const val PNG_CHUNK_OVERHEAD = 12

/** Length and type before a chunk's data. */
private const val PNG_CHUNK_HEADER = 8
private const val CHUNK_TYPE_BYTES = 4
private const val PNG_END = "IEND"
private val PNG_DRAWS =
    setOf("tRNS", "cHRM", "gAMA", "iCCP", "sBIT", "sRGB", "cICP", "mDCV", "cLLI") +
        setOf("bKGD", "hIST", "pHYs", "sPLT", "acTL", "fcTL", "fdAT")
private val WEBP_DRAWS = setOf("VP8 ", "VP8L", "VP8X", "ALPH", "ANIM", "ANMF", "ICCP")
private const val WEBP_HEADER_BYTES = 12
private const val WEBP_CHUNK_HEADER = 8

/** Every VP8X flag but EXIF (0x08) and XMP (0x04). */
private const val NO_METADATA_FLAGS = 0xF3
