package com.otusfoss.mail.core.remoteimages.data

import com.otusfoss.mail.core.remoteimages.data.ImageFixtures.avif
import com.otusfoss.mail.core.remoteimages.data.ImageFixtures.be
import com.otusfoss.mail.core.remoteimages.data.ImageFixtures.box
import com.otusfoss.mail.core.remoteimages.data.ImageFixtures.gif
import com.otusfoss.mail.core.remoteimages.data.ImageFixtures.gifComment
import com.otusfoss.mail.core.remoteimages.data.ImageFixtures.jpeg
import com.otusfoss.mail.core.remoteimages.data.ImageFixtures.latin1
import com.otusfoss.mail.core.remoteimages.data.ImageFixtures.le
import com.otusfoss.mail.core.remoteimages.data.ImageFixtures.segment
import com.otusfoss.mail.core.remoteimages.domain.ImageType
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** Crafted headers that try to make the size walk disagree with a decoder, or run away. */
class ImageHeaderWalksTest {
    @Test
    fun walksJpegSegmentsSafely() {
        val manySegments = List(300) { segment(0xE1, ByteArray(4)) }
        assertNull(jpegSize(jpeg(64, 64, before = manySegments)))
        val scanFirst = SOI + segment(0xDA, ByteArray(4)) + jpeg(64, 64).copyOfRange(2, 110)
        assertNull(jpegSize(scanFirst))
        assertNull(jpegSize(SOI + bytes(0xFF, 0xE0, 0, 1) + jpeg(64, 64)))
        assertNull(jpegSize(SOI + bytes(0xFF, 0xE1, 0xFF, 0xFF)))
        assertNull(jpegSize(SOI + bytes(0xFF, 0xD9)))
        val tablesAreNoFrame = jpeg(64, 64, before = listOf(segment(0xC4, ByteArray(20)), segment(0xCC, ByteArray(2))))
        assertEquals(ImageSize(64, 64), jpegSize(tablesAreNoFrame))
    }

    @Test
    fun refusesAStuffedByteThatHidesTheRealFrame() {
        val fakeFrame = bytes(0xFF, 0xC0, 0x00, 0x0B, 8, 0, 8, 0, 8, 1, 1, 0x11, 0)
        val comment = bytes(0xFF, 0xFE) + be(fakeFrame.size + 2L, 2) + fakeFrame
        val realFrame = segment(0xC0, bytes(8) + be(200, 2) + be(300, 2) + bytes(1, 1, 0x11, 0))
        val rest = segment(0xDA, bytes(1, 1, 0, 0, 0x3F, 0)) + bytes(0x12, 0xFF, 0xD9)
        assertEquals(ImageSize(300, 200), jpegSize(SOI + comment + realFrame + rest))
        val stuffed = SOI + bytes(0xFF, 0x00, 0x00, 0x06) + comment + realFrame + rest
        assertNull(jpegSize(stuffed))
        assertNull(acceptedImageType(stuffed))
    }

    @Test
    fun refusesReservedMarkersRepeatedStartsAndShortFrameHeaders() {
        listOf(0x02, 0x4F, 0xBF, 0xD8).forEach { marker ->
            assertNull(jpegSize(SOI + bytes(0xFF, marker, 0, 4, 0, 0) + AFTER_SOI), "$marker")
        }
        val shortFrame = SOI + segment(0xC0, bytes(8, 0)) + bytes(0x40, 0, 0x40) + AFTER_SOI
        assertNull(jpegSize(shortFrame))
    }

    @Test
    fun checksTheFirstGifFrameAgainstTheScreen() {
        assertEquals(ImageSize(100, 100), gifSize(gif(100, 100, frame = listOf(10, 10, 20, 20))))
        assertNull(gifSize(gif(100, 100, frame = listOf(50, 50, 60, 60))))
        assertNull(gifSize(gif(100, 100, frame = listOf(0, 0, 65_535, 1))))
        assertNull(acceptedImageType(gif(1, 1, frame = listOf(0, 0, 10_000, 10_000))))
        val commented = gif(64, 64, extensions = listOf(gifComment(ByteArray(600) { 'x'.code.toByte() })))
        assertEquals(ImageType.Gif, acceptedImageType(commented))
        assertNull(gifSize(gif(64, 64, extensions = List(70) { gifComment(ByteArray(1)) })))
        val trailerFirst = latin1("GIF89a") + le(64, 2) + le(64, 2) + bytes(0, 0, 0) + latin1(";")
        assertNull(gifSize(trailerFirst))
        val unterminated = latin1("GIF89a") + le(64, 2) + le(64, 2) + bytes(0, 0, 0, 0x21, 0xFE, 10) + ByteArray(5)
        assertNull(gifSize(unterminated))
        val unknownBlock =
            latin1("GIF89a") + le(64, 2) + le(64, 2) + bytes(0, 0, 0, 0x99) + gif(64, 64).copyOfRange(13, 40)
        assertNull(gifSize(unknownBlock))
    }

    @Test
    fun walksAvifBoxesSafely() {
        val ftyp = avif(64L to 64L).copyOfRange(0, 24)
        assertNull(avifSize(ftyp + be(0, 4) + latin1("meta")))
        assertNull(avifSize(ftyp + be(0x7FFFFFFF, 4) + latin1("meta") + ByteArray(32)))
        assertNull(avifSize(ftyp + be(4, 4) + latin1("meta") + ByteArray(32)))
        assertNull(avifSize(ftyp + be(1, 4) + latin1("meta") + be(-1, 8)))
        assertNull(avifSize(ftyp + box("meta", be(0, 4) + box("iprp", box("ipco", box("pixi", ByteArray(4)))))))
        assertNull(
            acceptedImageType(ftyp + box("meta", be(0, 4) + box("iprp", box("ipco", box("ispe", ByteArray(8)))))),
        )
        val trailing = box("ipco", box("ispe", be(0, 4) + be(64, 4) + be(64, 4)) + ByteArray(3))
        assertNull(avifSize(ftyp + box("meta", be(0, 4) + box("iprp", trailing))))
    }

    @Test
    fun refusesABombHiddenBehindPaddingBoxes() {
        assertNull(acceptedImageType(avif(64L to 64L, 100_000L to 100_000L, padding = 63)))
        assertNull(acceptedImageType(avif(64L to 64L, 64L to 64L, padding = 63)))
        assertEquals(ImageType.Avif, acceptedImageType(avif(64L to 64L, 64L to 64L, padding = 62)))
    }

    @Test
    fun refusesImageSequences() {
        assertNull(acceptedImageType(avif(64L to 64L, major = "avis", compatible = listOf("msf1", "miaf"))))
        assertNull(acceptedImageType(avif(64L to 64L, major = "avis", compatible = listOf("avif", "mif1"))))
        assertNull(acceptedImageType(avif(64L to 64L, topLevel = box("moov", box("mvhd", ByteArray(100))))))
    }

    private companion object {
        val SOI = bytes(0xFF, 0xD8)
        val AFTER_SOI = jpeg(64, 64).let { it.copyOfRange(2, it.size) }

        fun bytes(vararg values: Int): ByteArray = ByteArray(values.size) { values[it].toByte() }
    }
}
