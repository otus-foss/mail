package com.otusfoss.mail.feature.compose.domain

import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class HeifMetadataTest {
    private fun bytes(vararg values: Int) = ByteArray(values.size) { values[it].toByte() }

    private fun u16(value: Int) = bytes(value shr 8, value)

    private fun u32(value: Int) = bytes(value shr 24, value shr 16, value shr 8, value)

    private fun box(
        type: String,
        vararg content: ByteArray,
    ): ByteArray {
        val body = content.fold(ByteArray(0)) { all, it -> all + it }
        return u32(body.size + 8) + type.encodeToByteArray() + body
    }

    private fun fullBox(
        type: String,
        version: Int,
        vararg content: ByteArray,
    ) = box(type, bytes(version, 0, 0, 0), *content)

    private fun text(value: String) = value.encodeToByteArray() + bytes(0)

    private val pixels = "HEVC pixels".encodeToByteArray()
    private val exif = bytes(0, 0, 0, 6) + "Exif".encodeToByteArray() + bytes(0, 0) + "GPS 47.37N".encodeToByteArray()
    private val xmp = "<x:xmpmeta>Canon</x:xmpmeta>".encodeToByteArray()

    private fun ftyp(brand: String) = box("ftyp", brand.encodeToByteArray(), u32(0), "mif1".encodeToByteArray())

    private val ftyp = ftyp("heic")

    private val items =
        fullBox(
            "iinf",
            0,
            u16(3),
            fullBox("infe", 2, u16(1), u16(0), "hvc1".encodeToByteArray(), text("")),
            fullBox("infe", 2, u16(2), u16(0), "Exif".encodeToByteArray(), text("")),
            fullBox("infe", 2, u16(3), u16(0), "mime".encodeToByteArray(), text("XMP"), text("application/rdf+xml")),
        )

    /** An `iloc` box, version 1, with 4-byte offsets and lengths and one extent per item. */
    private fun locations(vararg items: IntArray) =
        fullBox(
            "iloc",
            1,
            bytes(0x44, 0x00),
            u16(items.size),
            *items
                .map { (id, method, offset, length) ->
                    u16(id) + u16(method) + u16(0) + u16(1) + u32(offset) +
                        u32(length)
                }.toTypedArray(),
        )

    /** A HEIC with pixels, EXIF, and XMP in its `mdat` box, placed by file offsets. */
    private fun heic(
        brand: String = "heic",
        extra: ByteArray = ByteArray(0),
    ): ByteArray {
        fun file(at: Int): ByteArray {
            val iloc =
                locations(
                    intArrayOf(1, 0, at, pixels.size),
                    intArrayOf(2, 0, at + pixels.size, exif.size),
                    intArrayOf(
                        3,
                        0,
                        at + pixels.size + exif.size,
                        xmp.size,
                    ),
                )
            return ftyp(brand) + fullBox("meta", 0, items, iloc) + extra + box("mdat", pixels, exif, xmp)
        }
        val start = file(0).size - pixels.size - exif.size - xmp.size
        return file(start)
    }

    private fun ByteArray.has(text: String) = decodeToString().contains(text)

    @Test
    fun aHeicLosesItsExifAndXmpButKeepsItsPixelsAndLayout() {
        val photo = heic()
        val clean = assertNotNull(withoutImageMetadata(photo))
        assertEquals(photo.size, clean.size, "Offsets stay where they were")
        assertTrue(clean.has("HEVC pixels"))
        listOf("GPS", "xmpmeta", "Canon").forEach { assertFalse(clean.has(it), it) }
        val metadataStart = photo.size - exif.size - xmp.size
        assertContentEquals(photo.copyOfRange(0, metadataStart), clean.copyOfRange(0, metadataStart))
    }

    @Test
    fun xmpInATopLevelUuidBoxOrInTheItemDataBoxGoesToo() {
        val uuid = box("uuid", ByteArray(16) { 7 }, xmp)
        val clean = assertNotNull(withoutImageMetadata(heic(extra = uuid)))
        assertFalse(clean.has("xmpmeta"))
        assertTrue(clean.has("free"))
        val inIdat =
            ftyp +
                fullBox(
                    "meta",
                    0,
                    items,
                    locations(intArrayOf(3, 1, 0, xmp.size)),
                    box("idat", xmp),
                )
        assertFalse(assertNotNull(withoutImageMetadata(inIdat)).has("xmpmeta"))
    }

    @Test
    fun anAvifIsRecognizedAndAnAnimatedOneCannotBeCleaned() {
        val avif = heic(brand = "avif")
        assertFalse(assertNotNull(withoutImageMetadata(avif)).has("GPS"))
        assertNull(withoutImageMetadata(avif + box("moov", "track metadata".encodeToByteArray())))
        assertNull(withoutImageMetadata(avif + box("mpvd", "the video of a motion photo".encodeToByteArray())))
        val video = box("ftyp", "isom".encodeToByteArray(), u32(0)) + box("moov")
        assertTrue(withoutImageMetadata(video) === video, "Other ISO files are not photos")
    }

    @Test
    fun metadataTheCleanerCannotPlaceIsNeverPassedOffAsCleaned() {
        assertNull(withoutImageMetadata(ftyp + fullBox("meta", 0, items)), "EXIF without locations")
        val byReference = ftyp + fullBox("meta", 0, items, locations(intArrayOf(2, 2, 0, 4)))
        assertNull(withoutImageMetadata(byReference))
    }
}
