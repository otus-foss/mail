package com.otusfoss.mail.core.remoteimages.data

import com.otusfoss.mail.core.remoteimages.data.ImageFixtures.avif
import com.otusfoss.mail.core.remoteimages.data.ImageFixtures.box
import com.otusfoss.mail.core.remoteimages.data.ImageFixtures.gif
import com.otusfoss.mail.core.remoteimages.data.ImageFixtures.jpeg
import com.otusfoss.mail.core.remoteimages.data.ImageFixtures.latin1
import com.otusfoss.mail.core.remoteimages.data.ImageFixtures.png
import com.otusfoss.mail.core.remoteimages.data.ImageFixtures.segment
import com.otusfoss.mail.core.remoteimages.data.ImageFixtures.webpExtended
import com.otusfoss.mail.core.remoteimages.data.ImageFixtures.webpLossless
import com.otusfoss.mail.core.remoteimages.data.ImageFixtures.webpLossy
import com.otusfoss.mail.core.remoteimages.domain.ImageType
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class ImageHeadersTest {
    @Test
    fun sniffsEachAcceptedTypeAndReadsItsDeclaredSize() {
        val images =
            listOf(
                Triple(png(640, 480), ImageType.Png, ImageSize(640, 480)),
                Triple(gif(1, 1, "87a"), ImageType.Gif, ImageSize(1, 1)),
                Triple(gif(300, 200), ImageType.Gif, ImageSize(300, 200)),
                Triple(jpeg(1024, 768), ImageType.Jpeg, ImageSize(1024, 768)),
                Triple(jpeg(800, 600, sof = 0xC2), ImageType.Jpeg, ImageSize(800, 600)),
                Triple(webpLossy(320, 240), ImageType.WebP, ImageSize(320, 240)),
                Triple(webpLossless(16383, 2), ImageType.WebP, ImageSize(16383, 2)),
                Triple(webpExtended(5000, 4000), ImageType.WebP, ImageSize(5000, 4000)),
                Triple(avif(1920L to 1080L), ImageType.Avif, ImageSize(1920, 1080)),
                Triple(
                    avif(64L to 64L, major = "mif1", compatible = listOf("avis")),
                    ImageType.Avif,
                    ImageSize(64, 64),
                ),
            )
        images.forEach { (bytes, type, size) ->
            assertEquals(type, sniffImageType(bytes))
            assertEquals(size, declaredSize(bytes, type))
            assertEquals(type, acceptedImageType(bytes))
        }
    }

    @Test
    fun refusesEverythingThatIsNotAnAcceptedImage() {
        listOf(
            """<svg xmlns="http://www.w3.org/2000/svg" width="1" height="1"/>""",
            """<?xml version="1.0"?><svg xmlns="http://www.w3.org/2000/svg"/>""",
            "<!DOCTYPE html><html><body>not an image</body></html>",
            "",
            "GIF88a",
            "BM6\u0000\u0000\u0000",
            "RIFF\u0000\u0000\u0000\u0000WAVEfmt ",
            "\u001F\u008B\u0008\u0000",
        ).forEach { assertNull(acceptedImageType(latin1(it)), it) }
        val heic = avif(64L to 64L, major = "heic", compatible = listOf("mif1", "heix"))
        assertNull(sniffImageType(heic))
    }

    @Test
    fun refusesDimensionBombsOfEveryFormat() {
        listOf(
            png(100_000, 100_000),
            png(0xFFFFFFFFL, 0xFFFFFFFFL),
            png(0x80000001L, 0x80000001L),
            png(50_000_001, 1),
            gif(65_535, 65_535),
            jpeg(65_535, 65_535),
            jpeg(10_000, 10_000, sof = 0xC2),
            webpLossy(16_383, 16_383),
            webpLossless(16_384, 16_384),
            webpExtended(100_000, 100_000),
            avif(100_000L to 100_000L),
            avif(512L to 512L, 0xFFFFFFFFL to 0xFFFFFFFFL),
        ).forEach { assertNull(acceptedImageType(it)) }
        assertEquals(ImageType.Png, acceptedImageType(png(10_000, 5_000)))
    }

    @Test
    fun refusesZeroSizes() {
        listOf(png(0, 10), gif(10, 0), jpeg(0, 10), jpeg(10, 0), avif(0L to 0L), avif(64L to 64L, 0L to 64L))
            .forEach { assertNull(acceptedImageType(it)) }
    }

    @Test
    fun refusesHeadersCutShortAndNeverReadsPastTheEnd() {
        val headerEnds =
            listOf(
                png(64, 64) to 24,
                gif(64, 64) to 10,
                webpLossy(64, 64) to 30,
                webpLossless(64, 64) to 25,
                webpExtended(64, 64) to 30,
            )
        headerEnds.forEach { (image, end) ->
            assertNull(acceptedImageType(image.copyOf(end - 1)))
            assertEquals(sniffImageType(image), acceptedImageType(image.copyOf(end)))
        }
        val all = headerEnds.map { it.first } + listOf(jpeg(64, 64), avif(64L to 64L))
        all.forEach { image -> (0..image.size).forEach { acceptedImageType(image.copyOf(it)) } }
        val jpeg = jpeg(64, 64)
        assertNull(acceptedImageType(jpeg.copyOf(jpeg.size - 20)))
        val avif = avif(64L to 64L)
        assertNull(acceptedImageType(avif.copyOf(avif.size - 30)))
    }

    @Test
    fun walksJpegSegmentsSafely() {
        val manySegments = List(300) { segment(0xE1, ByteArray(4)) }
        assertNull(jpegSize(jpeg(64, 64, before = manySegments)))
        val scanFirst =
            byteArrayOf(0xFF.toByte(), 0xD8.toByte()) + segment(0xDA, ByteArray(4)) + jpeg(64, 64).copyOfRange(2, 110)
        assertNull(jpegSize(scanFirst))
        val lengthTooSmall =
            byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xE0.toByte(), 0, 1) + jpeg(64, 64)
        assertNull(jpegSize(lengthTooSmall))
        val pastTheEnd =
            byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xE1.toByte(), 0xFF.toByte(), 0xFF.toByte())
        assertNull(jpegSize(pastTheEnd))
        val noFrame = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xD9.toByte())
        assertNull(jpegSize(noFrame))
        val huffmanTablesAreNoFrame =
            jpeg(64, 64, before = listOf(segment(0xC4, ByteArray(20)), segment(0xCC, ByteArray(2))))
        assertEquals(ImageSize(64, 64), jpegSize(huffmanTablesAreNoFrame))
    }

    @Test
    fun walksAvifBoxesSafely() {
        val ftyp = avif(64L to 64L).copyOfRange(0, 24)
        val looping = ftyp + ImageFixtures.be(0, 4) + latin1("meta")
        assertNull(avifSize(looping))
        val oversized = ftyp + ImageFixtures.be(0x7FFFFFFF, 4) + latin1("meta") + ByteArray(32)
        assertNull(avifSize(oversized))
        val tooSmall = ftyp + ImageFixtures.be(4, 4) + latin1("meta") + ByteArray(32)
        assertNull(avifSize(tooSmall))
        val largeSize = ftyp + ImageFixtures.be(1, 4) + latin1("meta") + ImageFixtures.be(-1, 8)
        assertNull(avifSize(largeSize))
        val noExtent = ftyp + box("meta", ImageFixtures.be(0, 4) + box("iprp", box("ipco", box("pixi", ByteArray(4)))))
        assertNull(avifSize(noExtent))
        val shortExtent =
            ftyp + box("meta", ImageFixtures.be(0, 4) + box("iprp", box("ipco", box("ispe", ByteArray(8)))))
        assertNull(avifSize(shortExtent))
    }
}
