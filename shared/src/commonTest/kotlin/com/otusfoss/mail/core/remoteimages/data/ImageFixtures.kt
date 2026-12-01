package com.otusfoss.mail.core.remoteimages.data

/** Minimal image files with crafted headers, for sniffing and size checks; nothing here decodes. */
internal object ImageFixtures {
    fun png(
        width: Long,
        height: Long,
        padding: Int = 0,
    ): ByteArray =
        latin1("\u0089PNG\r\n\u001A\n") + be(13, 4) + latin1("IHDR") + be(width, 4) + be(height, 4) +
            byteArrayOf(8, 6, 0, 0, 0) + be(0, 4) + be(0, 4) + latin1("IEND") + ByteArray(padding)

    /**
     * A GIF with a two-colour global table, a graphic control extension and any [extensions], then
     * one frame of [frame] (left, top, width, height), the whole screen unless given.
     */
    fun gif(
        width: Long,
        height: Long,
        version: String = "89a",
        frame: List<Long> = listOf(0, 0, width, height),
        extensions: List<ByteArray> = emptyList(),
    ): ByteArray =
        latin1("GIF$version") + le(width, 2) + le(height, 2) + byteArrayOf(0x80.toByte(), 0, 0) + ByteArray(6) +
            byteArrayOf(0x21, 0xF9.toByte(), 4, 0, 0, 0, 0, 0) +
            extensions.fold(ByteArray(0)) { all, next -> all + next } +
            byteArrayOf(0x2C) + frame.fold(ByteArray(0)) { all, value -> all + le(value, 2) } + byteArrayOf(0) +
            byteArrayOf(2, 2, 0x4C, 0x01, 0) + latin1(";")

    /** A comment extension holding [text], split into data sub-blocks. */
    fun gifComment(text: ByteArray): ByteArray =
        byteArrayOf(0x21, 0xFE.toByte()) +
            text.toList().chunked(255).fold(ByteArray(0)) { all, block ->
                all + byteArrayOf(block.size.toByte()) +
                    block.toByteArray()
            } +
            byteArrayOf(0)

    /** A JPEG with an APP0 segment, padding fill bytes, and an SOF of [sof] after [before] segments. */
    fun jpeg(
        width: Long,
        height: Long,
        sof: Int = 0xC0,
        before: List<ByteArray> = listOf(segment(0xDB, ByteArray(65))),
    ): ByteArray =
        byteArrayOf(0xFF.toByte(), 0xD8.toByte()) +
            segment(0xE0, latin1("JFIF\u0000") + byteArrayOf(1, 1, 0, 0, 1, 0, 1, 0, 0)) +
            before.fold(ByteArray(0)) { all, next -> all + next } +
            byteArrayOf(0xFF.toByte()) +
            segment(sof, byteArrayOf(8) + be(height, 2) + be(width, 2) + byteArrayOf(1, 1, 0x11, 0)) +
            segment(0xDA, byteArrayOf(1, 1, 0, 0, 0x3F, 0)) +
            byteArrayOf(0x12, 0x34, 0xFF.toByte(), 0xD9.toByte())

    fun segment(
        marker: Int,
        body: ByteArray,
    ): ByteArray = byteArrayOf(0xFF.toByte(), marker.toByte()) + be(body.size + 2L, 2) + body

    fun webpLossy(
        width: Long,
        height: Long,
    ): ByteArray = riff("VP8 ", byteArrayOf(0x30, 0x01, 0x00, 0x9D.toByte(), 0x01, 0x2A) + le(width, 2) + le(height, 2))

    fun webpLossless(
        width: Long,
        height: Long,
    ): ByteArray = riff("VP8L", byteArrayOf(0x2F) + le((width - 1) or ((height - 1) shl 14), 4))

    fun webpExtended(
        width: Long,
        height: Long,
    ): ByteArray = riff("VP8X", be(0, 4) + le(width - 1, 3) + le(height - 1, 3))

    /** An AVIF whose `ipco` holds one `ispe` per entry of [extents], with [padding] boxes before the last one. */
    fun avif(
        vararg extents: Pair<Long, Long>,
        major: String = "avif",
        compatible: List<String> = listOf("mif1", "miaf"),
        padding: Int = 0,
        topLevel: ByteArray = ByteArray(0),
    ): ByteArray {
        val ftyp =
            box(
                "ftyp",
                latin1(major) + be(0, 4) + compatible.fold(ByteArray(0)) { all, brand -> all + latin1(brand) },
            )
        val properties =
            extents.dropLast(1).fold(ByteArray(0)) { all, (width, height) -> all + spatialExtent(width, height) } +
                ByteArray(0).let { List(padding) { box("free", ByteArray(0)) }.fold(it) { all, next -> all + next } } +
                extents.takeLast(1).fold(ByteArray(0)) { all, (width, height) -> all + spatialExtent(width, height) }
        val meta =
            box(
                "meta",
                be(0, 4) + box("hdlr", be(0, 4) + be(0, 4) + latin1("pict")) + box("iprp", box("ipco", properties)),
            )
        return ftyp + meta + topLevel + box("mdat", ByteArray(16))
    }

    private fun spatialExtent(
        width: Long,
        height: Long,
    ): ByteArray = box("ispe", be(0, 4) + be(width, 4) + be(height, 4))

    fun box(
        type: String,
        content: ByteArray,
    ): ByteArray = be(8L + content.size, 4) + latin1(type) + content

    private fun riff(
        chunk: String,
        data: ByteArray,
    ): ByteArray {
        val padded = data + ByteArray(data.size % 2)
        val body = latin1("WEBP") + latin1(chunk) + le(data.size.toLong(), 4) + padded
        return latin1("RIFF") + le(body.size.toLong(), 4) + body
    }

    fun latin1(text: String): ByteArray = ByteArray(text.length) { text[it].code.toByte() }

    fun be(
        value: Long,
        count: Int,
    ): ByteArray = ByteArray(count) { (value shr (8 * (count - 1 - it))).toByte() }

    fun le(
        value: Long,
        count: Int,
    ): ByteArray = ByteArray(count) { (value shr (8 * it)).toByte() }
}
