package com.otusfoss.mail.core.remoteimages.data

/**
 * The logical screen size of a GIF (GIF89a, section 18), when its first image fits on that screen.
 * A decoder may size its canvas by a frame rather than the screen, so the walk goes on past the
 * colour table and any extensions to the first image descriptor (section 20), and a frame that
 * reaches beyond the screen, a trailer before any frame, or a cut-short block gives null.
 */
internal fun gifSize(bytes: ByteArray): ImageSize? {
    val screen = sizeOrNull(bytes.littleEndian(SCREEN_AT, U16), bytes.littleEndian(SCREEN_AT + U16, U16)) ?: return null
    val frame = imageDescriptorAt(bytes, firstBlockAt(bytes), MAX_BLOCKS)?.let { frameAt(bytes, it) }
    return screen.takeIf { frame != null && frame.right <= screen.width && frame.bottom <= screen.height }
}

/** Where a frame's image reaches on the screen. */
private class Frame(
    val right: Long,
    val bottom: Long,
)

/** Where the first block starts: after the header, the screen descriptor, and any global colour table. */
private fun firstBlockAt(bytes: ByteArray): Int? =
    bytes.byteAt(PACKED_AT)?.let { packed ->
        val table = if (packed and COLOR_TABLE_FLAG != 0) COLOR_BYTES shl ((packed and COLOR_SIZE_MASK) + 1) else 0
        BLOCKS_AT + table
    }

/** The image descriptor at or after [at], skipping at most [blocksLeft] extensions. */
private tailrec fun imageDescriptorAt(
    bytes: ByteArray,
    at: Int?,
    blocksLeft: Int,
): Int? {
    val introducer = at?.takeIf { blocksLeft > 0 }?.let(bytes::byteAt)
    return when {
        at == null || introducer == null -> null
        introducer == IMAGE_SEPARATOR -> at
        introducer == EXTENSION_INTRODUCER -> imageDescriptorAt(bytes, afterSubBlocks(bytes, at + 2), blocksLeft - 1)
        else -> null
    }
}

/** Where the data sub-blocks starting at [start] end, after their zero-size terminator; null when cut short. */
private fun afterSubBlocks(
    bytes: ByteArray,
    start: Int,
): Int? {
    var at = start
    var size = bytes.byteAt(at)
    while (size != null && size != 0) {
        at += size + 1
        size = bytes.byteAt(at)
    }
    return size?.let { at + 1 }
}

/** The left, top, width, and height of the image descriptor at [at], as where it reaches. */
private fun frameAt(
    bytes: ByteArray,
    at: Int,
): Frame? {
    val offset = sizeOrNull(bytes.littleEndian(at + LEFT_AT, U16), bytes.littleEndian(at + LEFT_AT + U16, U16))
    val size = sizeOrNull(bytes.littleEndian(at + WIDTH_AT, U16), bytes.littleEndian(at + WIDTH_AT + U16, U16))
    return if (offset == null || size == null) null else Frame(offset.width + size.width, offset.height + size.height)
}

private const val U16 = 2
private const val SCREEN_AT = 6
private const val PACKED_AT = 10
private const val BLOCKS_AT = 13
private const val COLOR_TABLE_FLAG = 0x80
private const val COLOR_SIZE_MASK = 0x07
private const val COLOR_BYTES = 3
private const val LEFT_AT = 1
private const val WIDTH_AT = 5
private const val IMAGE_SEPARATOR = 0x2C
private const val EXTENSION_INTRODUCER = 0x21

/** Enough for any real GIF before its first frame: a few application, comment, and control extensions. */
private const val MAX_BLOCKS = 64
