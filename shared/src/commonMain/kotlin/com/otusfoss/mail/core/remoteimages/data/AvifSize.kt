package com.otusfoss.mail.core.remoteimages.data

/** Whether [bytes] starts with an ISO BMFF `ftyp` box whose major or compatible brands name AVIF. */
internal fun isAvif(bytes: ByteArray): Boolean {
    val ftyp =
        boxAt(bytes, 0, bytes.size)?.takeIf { it.type == "ftyp" && it.end - it.start <= MAX_FTYP_BYTES } ?: return false
    // The major brand, the minor version (skipped), then the compatible brands.
    return (ftyp.start..ftyp.end - FOURCC step FOURCC)
        .filter { it != ftyp.start + FOURCC }
        .any { bytes.latin1At(it, FOURCC) in AVIF_BRANDS }
}

/**
 * The largest image spatial extent (`ispe`, ISO/IEC 23008-12, 6.5.3) an AVIF declares in its
 * `meta` › `iprp` › `ipco` boxes. Taking the largest covers a grid, its tiles, an alpha plane, and
 * thumbnails alike. Null when there is none.
 */
internal fun avifSize(bytes: ByteArray): ImageSize? =
    boxes(bytes, 0, bytes.size)
        .firstOrNull { it.type == "meta" }
        ?.let { meta -> child(bytes, meta, "iprp", skip = FULL_BOX_HEADER) }
        ?.let { iprp -> child(bytes, iprp, "ipco") }
        ?.let { ipco -> boxes(bytes, ipco.start, ipco.end) }
        ?.filter { it.type == "ispe" }
        ?.mapNotNull { spatialExtent(bytes, it) }
        ?.maxByOrNull(::weight)

/** The first box of [type] in [parent], after [skip] bytes, such as a full box's version and flags. */
private fun child(
    bytes: ByteArray,
    parent: Box,
    type: String,
    skip: Int = 0,
): Box? = boxes(bytes, parent.start + skip, parent.end).firstOrNull { it.type == type }

/** How large [size] counts when choosing the largest: a zero side counts as largest, so it is refused. */
private fun weight(size: ImageSize): Long =
    if (size.width == 0L || size.height == 0L) {
        Long.MAX_VALUE
    } else {
        size.width.coerceAtMost(SIDE_CAP) * size.height.coerceAtMost(SIDE_CAP)
    }

private fun spatialExtent(
    bytes: ByteArray,
    box: Box,
): ImageSize? =
    if (box.end - box.start < FULL_BOX_HEADER + 2 * U32) {
        null
    } else {
        sizeOrNull(
            bytes.bigEndian(box.start + FULL_BOX_HEADER, U32),
            bytes.bigEndian(box.start + FULL_BOX_HEADER + U32, U32),
        )
    }

/** An ISO BMFF box: its four-letter [type], and where its content starts and ends. */
private class Box(
    val type: String,
    val start: Int,
    val end: Int,
)

/**
 * The boxes from [from] to [to], at most [MAX_BOXES]. The walk stops at the first box whose size is
 * too small or runs past [to], so a crafted size can neither loop nor read outside the parent.
 */
private fun boxes(
    bytes: ByteArray,
    from: Int,
    to: Int,
): List<Box> =
    buildList {
        var at = from
        while (size < MAX_BOXES && at < to) {
            val box = boxAt(bytes, at, to) ?: break
            add(box)
            at = box.end
        }
    }

private fun boxAt(
    bytes: ByteArray,
    at: Int,
    to: Int,
): Box? {
    val declared = bytes.bigEndian(at, U32)
    val type = bytes.latin1At(at + U32, FOURCC)
    val header = if (declared == LARGE_SIZE) BOX_HEADER + U64 else BOX_HEADER
    val size =
        when (declared) {
            LARGE_SIZE -> bytes.bigEndian(at + BOX_HEADER, U64)
            TO_END -> (to - at).toLong()
            else -> declared
        }?.takeIf { it >= header && it <= to - at }
    return if (type == null || size == null) null else Box(type, at + header, at + size.toInt())
}

private const val MAX_BOXES = 64
private const val MAX_FTYP_BYTES = 1024
private const val U32 = 4
private const val U64 = 8
private const val FOURCC = 4
private const val BOX_HEADER = 8
private const val FULL_BOX_HEADER = 4
private const val LARGE_SIZE = 1L

/** Caps each side when comparing, so two 32-bit sides cannot overflow their product. */
private const val SIDE_CAP = 1L shl 31
private const val TO_END = 0L
private val AVIF_BRANDS = setOf("avif", "avis")
