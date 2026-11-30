package com.otusfoss.mail.core.remoteimages.data

import com.otusfoss.mail.core.remoteimages.domain.ImageType

/**
 * The type of [bytes] when it is an accepted image whose header declares a size of at most
 * `MAX_IMAGE_PIXELS`, or null. Only the first bytes decide the type, never a server's headers, so
 * SVG, HTML, or a compressed body is refused however it is labelled.
 */
internal fun acceptedImageType(bytes: ByteArray): ImageType? =
    sniffImageType(bytes)?.takeIf { declaredSize(bytes, it)?.isAcceptable() == true }

/** The image type [bytes] starts with: JPEG, PNG, GIF87a or GIF89a, WebP, or AVIF by its `ftyp` brands. */
internal fun sniffImageType(bytes: ByteArray): ImageType? =
    when {
        bytes.matchesAt(0, JPEG_START) -> ImageType.Jpeg
        bytes.matchesAt(0, PNG_SIGNATURE) -> ImageType.Png
        bytes.matchesAt(0, GIF87) || bytes.matchesAt(0, GIF89) -> ImageType.Gif
        bytes.matchesAt(0, RIFF) && bytes.matchesAt(WEBP_FORM_AT, WEBP) -> ImageType.WebP
        isAvif(bytes) -> ImageType.Avif
        else -> null
    }

/** The size [bytes] of [type] declares, or null when its header is cut short or makes no sense. */
internal fun declaredSize(
    bytes: ByteArray,
    type: ImageType,
): ImageSize? =
    when (type) {
        ImageType.Jpeg -> jpegSize(bytes)
        ImageType.Png -> pngSize(bytes)
        ImageType.Gif -> gifSize(bytes)
        ImageType.WebP -> webpSize(bytes)
        ImageType.Avif -> avifSize(bytes)
    }

/** PNG's first chunk must be `IHDR`, whose first fields are the width and height (RFC 2083, 4.1.1). */
private fun pngSize(bytes: ByteArray): ImageSize? =
    if (bytes.matchesAt(PNG_CHUNK_TYPE_AT, IHDR)) {
        sizeOrNull(bytes.bigEndian(PNG_WIDTH_AT, U32), bytes.bigEndian(PNG_WIDTH_AT + U32, U32))
    } else {
        null
    }

/** The logical screen size after GIF's signature, little-endian (GIF89a, section 18). */
private fun gifSize(bytes: ByteArray): ImageSize? =
    sizeOrNull(bytes.littleEndian(GIF_SCREEN_AT, U16), bytes.littleEndian(GIF_SCREEN_AT + U16, U16))

/** The canvas size of a WebP's first chunk: lossy `VP8 `, lossless `VP8L`, or extended `VP8X`. */
private fun webpSize(bytes: ByteArray): ImageSize? =
    when (bytes.latin1At(WEBP_CHUNK_AT, FOURCC)) {
        "VP8 " -> lossyWebpSize(bytes)
        "VP8L" -> losslessWebpSize(bytes)
        "VP8X" -> extendedWebpSize(bytes)
        else -> null
    }

/** A key frame's start code, then 14-bit width and height with 2 scale bits each (RFC 6386, 9.1). */
private fun lossyWebpSize(bytes: ByteArray): ImageSize? =
    if (bytes.matchesAt(VP8_START_CODE_AT, VP8_START_CODE)) {
        sizeOrNull(
            bytes.littleEndian(VP8_SIZE_AT, U16)?.and(VP8_SIZE_MASK),
            bytes.littleEndian(VP8_SIZE_AT + U16, U16)?.and(VP8_SIZE_MASK),
        )
    } else {
        null
    }

/** The signature byte, then 14 bits each of width and height minus one (RFC 9649, 3.2). */
private fun losslessWebpSize(bytes: ByteArray): ImageSize? =
    bytes
        .littleEndian(WEBP_DATA_AT + 1, U32)
        ?.takeIf { bytes.byteAt(WEBP_DATA_AT) == VP8L_SIGNATURE }
        ?.let { bits -> ImageSize((bits and VP8L_SIZE_MASK) + 1, ((bits shr VP8L_SIZE_BITS) and VP8L_SIZE_MASK) + 1) }

/** Flags and reserved bytes, then 24 bits each of canvas width and height minus one (RFC 9649, 2.7). */
private fun extendedWebpSize(bytes: ByteArray): ImageSize? =
    sizeOrNull(
        bytes.littleEndian(VP8X_CANVAS_AT, U24)?.plus(1),
        bytes.littleEndian(VP8X_CANVAS_AT + U24, U24)?.plus(1),
    )

private const val JPEG_START = "\u00FF\u00D8\u00FF"
private const val PNG_SIGNATURE = "\u0089PNG\r\n\u001A\n"
private const val GIF87 = "GIF87a"
private const val GIF89 = "GIF89a"
private const val RIFF = "RIFF"
private const val WEBP = "WEBP"
private const val IHDR = "IHDR"
private const val VP8_START_CODE = "\u009D\u0001*"

private const val U16 = 2
private const val U24 = 3
private const val U32 = 4
private const val FOURCC = 4
private const val PNG_CHUNK_TYPE_AT = 12
private const val PNG_WIDTH_AT = 16
private const val GIF_SCREEN_AT = 6
private const val WEBP_FORM_AT = 8
private const val WEBP_CHUNK_AT = 12
private const val WEBP_DATA_AT = 20
private const val VP8_START_CODE_AT = 23
private const val VP8_SIZE_AT = 26
private const val VP8_SIZE_MASK = 0x3FFFL
private const val VP8L_SIGNATURE = 0x2F
private const val VP8L_SIZE_BITS = 14
private const val VP8L_SIZE_MASK = 0x3FFFL
private const val VP8X_CANVAS_AT = 24
