package com.otusfoss.mail.feature.compose.domain

/** Whether [ImageBytes] start with an ISO base media `ftyp` box that names a HEIF or AVIF brand. */
internal fun ImageBytes.isHeif(): Boolean {
    if (text(INT_BYTES, INT_BYTES) != "ftyp") return false
    val end = minOf(u32(0), size.toLong()).toInt()
    return (BRANDS_AT until end step INT_BYTES)
        .filter { it != MINOR_VERSION_AT }
        .any { text(it, INT_BYTES) in HEIF_BRANDS }
}

/**
 * A copy of the HEIF or AVIF [image] with the data of its EXIF and XMP items overwritten with
 * zeros, and its top-level `uuid` boxes, where some cameras keep XMP, turned into empty `free`
 * boxes. Overwriting keeps every box size and item offset, so the pixels and their rotation, which
 * HEIF stores apart from EXIF, stay readable. A file with a movie box, whose tracks may carry
 * metadata of their own, with the video of a motion photo (`mpvd`), which holds its own place, or
 * with a metadata item the cleaner cannot place, is [MalformedImage].
 */
internal fun heifWithoutMetadata(image: ImageBytes): ByteArray {
    val boxes = image.boxes(0, image.size)
    if (boxes.any { it.type == "moov" || it.type == "mpvd" }) malformed()
    val meta = boxes.firstOrNull { it.type == "meta" } ?: malformed()
    val children = image.boxes(meta.content + FULL_BOX_HEADER, meta.end)
    val items = children.firstOrNull { it.type == "iinf" }?.let { image.metadataItems(it) }.orEmpty()
    val iloc = children.firstOrNull { it.type == "iloc" }
    if (items.isNotEmpty() && iloc == null) malformed()
    val idat = children.firstOrNull { it.type == "idat" }
    val cleaned = image.bytes.copyOf(image.size)
    iloc?.let { ItemLocations(image, it, idat).of(items) }.orEmpty().forEach { cleaned.fill(0, it.first, it.last + 1) }
    boxes.filter { it.type == "uuid" }.forEach { box ->
        "free".encodeToByteArray().copyInto(cleaned, box.start + INT_BYTES)
        cleaned.fill(0, box.content, box.end)
    }
    return cleaned
}

/** A box from [start] to [end], whose data begins at [content]. */
private class Box(
    val start: Int,
    val type: String,
    val content: Int,
    val end: Int,
)

/** The boxes from [from] to [to]. A box cut off by the end of the file ends there. */
private fun ImageBytes.boxes(
    from: Int,
    to: Int,
): List<Box> =
    buildList {
        var at = from
        while (at + BOX_HEADER <= to) {
            val box = box(at, to)
            add(box)
            at = box.end
        }
    }

private fun ImageBytes.box(
    at: Int,
    limit: Int,
): Box {
    val size = u32(at)
    val header = if (size == LARGE_SIZE) LARGE_BOX_HEADER else BOX_HEADER
    if (at + header > limit) malformed()
    val length =
        when (size) {
            TO_END -> (limit - at).toLong()
            LARGE_SIZE -> number(at + BOX_HEADER, LONG_BYTES)
            else -> size
        }
    if (length < header) malformed()
    return Box(at, text(at + INT_BYTES, INT_BYTES), at + header, minOf(at + length, limit.toLong()).toInt())
}

/** The ids of the EXIF and XMP items an `iinf` box lists. */
private fun ImageBytes.metadataItems(iinf: Box): Set<Long> {
    val entries = iinf.content + FULL_BOX_HEADER + if (u8(iinf.content) == 0) SHORT_BYTES else INT_BYTES
    return boxes(entries, iinf.end)
        .filter { it.type == "infe" }
        .mapNotNull { metadataItem(it) }
        .toSet()
}

/** The id of the item an `infe` box describes, when it is EXIF or XMP. */
private fun ImageBytes.metadataItem(infe: Box): Long? {
    val version = u8(infe.content)
    val idAt = infe.content + FULL_BOX_HEADER
    val idBytes = if (version >= LONG_ID_VERSION) INT_BYTES else SHORT_BYTES
    // Item info before version 2 has no item type and names its content type after the item name.
    val typeAt = idAt + idBytes + SHORT_BYTES
    val typed = version >= TYPED_VERSION
    val metadata =
        when (if (typed) text(typeAt, INT_BYTES) else "mime") {
            "Exif" -> true
            "mime" -> contentType(if (typed) typeAt + INT_BYTES else typeAt, infe.end) == XMP_TYPE
            else -> false
        }
    return if (metadata) number(idAt, idBytes) else null
}

/** The content type that follows the item name at [nameAt] in an `infe` box ending at [limit]. */
private fun ImageBytes.contentType(
    nameAt: Int,
    limit: Int,
): String {
    val at = stringEnd(nameAt, limit)
    return text(at, stringEnd(at, limit) - 1 - at)
}

/** Where the byte after the zero that ends the string at [at] is. */
private fun ImageBytes.stringEnd(
    at: Int,
    limit: Int,
): Int = (at until limit).firstOrNull { u8(it) == 0 }?.plus(1) ?: malformed()

/** Reads an `iloc` box: where in the file, or in the `idat` box, each item's data lies. */
private class ItemLocations(
    private val image: ImageBytes,
    private val iloc: Box,
    private val idat: Box?,
) {
    private val version = image.u8(iloc.content)
    private var at = iloc.content + FULL_BOX_HEADER

    private fun readNumber(length: Int): Long {
        val value = image.number(at, length)
        at += length
        return value
    }

    /** The byte ranges that hold the data of [items], cut off where the file or `idat` box ends. */
    fun of(items: Set<Long>): List<IntRange> {
        val sizes = readNumber(SHORT_BYTES).toInt()
        val offsetSize = sizes shr OFFSET_SIZE_SHIFT and NIBBLE
        val lengthSize = sizes shr LENGTH_SIZE_SHIFT and NIBBLE
        val baseOffsetSize = sizes shr BASE_OFFSET_SIZE_SHIFT and NIBBLE
        val indexSize = if (version >= 1) sizes and NIBBLE else 0
        val idBytes = if (version >= 2) INT_BYTES else SHORT_BYTES
        val count = readNumber(idBytes)
        if (count > image.size) malformed()
        return buildList {
            repeat(count.toInt()) {
                val id = readNumber(idBytes)
                val method = if (version >= 1) readNumber(SHORT_BYTES).toInt() and NIBBLE else FILE_OFFSET
                val reference = readNumber(SHORT_BYTES)
                val base = readNumber(baseOffsetSize)
                repeat(readNumber(SHORT_BYTES).toInt()) {
                    readNumber(indexSize)
                    val offset = base + readNumber(offsetSize)
                    val length = readNumber(lengthSize)
                    // A reference other than 0 keeps the data in another file, which is not sent.
                    if (id in items && reference == 0L) range(method, offset, length)?.let { add(it) }
                }
            }
        }
    }

    private fun range(
        method: Int,
        offset: Long,
        length: Long,
    ): IntRange? {
        val (start, limit) =
            when (method) {
                FILE_OFFSET -> 0 to image.size
                IDAT_OFFSET -> (idat ?: malformed()).let { it.content to it.end }
                else -> malformed()
            }
        if (length == 0L) malformed()
        val from = start + offset
        val to = minOf(from + length, limit.toLong())
        return if (from >= to) null else from.toInt() until to.toInt()
    }
}

private const val BOX_HEADER = 8
private const val LARGE_BOX_HEADER = 16
private const val FULL_BOX_HEADER = 4
private const val LONG_BYTES = 8
private const val TO_END = 0L
private const val LARGE_SIZE = 1L
private const val BRANDS_AT = 8
private const val MINOR_VERSION_AT = 12
private const val TYPED_VERSION = 2
private const val LONG_ID_VERSION = 3
private const val FILE_OFFSET = 0
private const val IDAT_OFFSET = 1
private const val NIBBLE = 0xF
private const val OFFSET_SIZE_SHIFT = 12
private const val LENGTH_SIZE_SHIFT = 8
private const val BASE_OFFSET_SIZE_SHIFT = 4
private const val XMP_TYPE = "application/rdf+xml"
private val HEIF_BRANDS = setOf("mif1", "mif2", "msf1", "heic", "heix", "heim", "heis", "hevc", "hevx", "avif", "avis")
