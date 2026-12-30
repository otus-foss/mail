package com.otusfoss.mail

import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.RectF
import androidx.compose.ui.unit.IntSize
import androidx.core.graphics.createBitmap
import androidx.exifinterface.media.ExifInterface
import androidx.test.core.app.ApplicationProvider
import com.otusfoss.mail.core.files.StoredFile
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.ByteArrayOutputStream
import java.io.DataOutputStream
import java.io.File
import java.util.zip.CRC32

/** The viewer reads what a file is from its bytes, shows images upright on white, and keeps to limits. */
@RunWith(RobolectricTestRunner::class)
class AndroidPagedFilesTest {
    private val app = ApplicationProvider.getApplicationContext<OtusMailApplication>()

    private fun file(
        name: String,
        bytes: ByteArray,
    ): File = File(app.cacheDir, name).apply { writeBytes(bytes) }

    private fun open(source: File) =
        runBlocking {
            AndroidPagedFiles(app).open(StoredFile(source.path, source.name, "application/pdf", 1, kept = false))
        }

    @Test
    fun aPdfIsKnownByItsHeaderInTheFirstKilobyte() {
        assertTrue(file("a", "%PDF-1.7\n".toByteArray()).hasPdfHeader())
        assertTrue(file("b", ("\uFEFF junk\n%PDF-1.4\n").toByteArray()).hasPdfHeader())
        assertFalse(file("c", (" ".repeat(2000) + "%PDF-1.4").toByteArray()).hasPdfHeader())
        assertFalse(file("empty.pdf", ByteArray(0)).hasPdfHeader())
        assertFalse(File(app.cacheDir, "gone.pdf").hasPdfHeader())
    }

    @Test
    fun filesThatAreNeitherAreNotOpened() {
        assertNull(open(file("empty.pdf", ByteArray(0))))
        assertNull(open(file("random.pdf", ByteArray(4096) { (it * 31 % 251).toByte() })))
        assertNull(open(file("cut.png", png(createBitmap(8, 8)).copyOf(20))))
        assertNull(open(File(app.cacheDir, "gone.jpg")))
    }

    @Test
    fun anImageIsOnePageInItsOwnShapeWhateverItIsCalled() {
        val opened = checkNotNull(open(file("ticket.pdf", png(createBitmap(40, 20)))))

        assertEquals(listOf(2f), opened.pageRatios)
        runBlocking {
            assertEquals(40, opened.render(0, IntSize(400, 200))?.width)
            opened.close()
        }
    }

    @Test
    fun transparencyIsLaidOnWhite() {
        val page = checkNotNull(decodePage(file("clear.png", png(createBitmap(4, 4)))))

        assertEquals(Color.WHITE, page.getPixel(1, 1))
    }

    @Test
    fun aLargeImageIsSampledDown() {
        val wide = createBitmap(9000, 40).apply { eraseColor(Color.RED) }

        val page = checkNotNull(decodePage(file("wide.png", png(wide))))

        assertEquals(2250, page.width)
        assertEquals(1, sampleSize(4096, 100))
        assertEquals(2, sampleSize(100, 4097))
        assertEquals(4, sampleSize(16320, 12240))
    }

    @Test
    fun anImageThatClaimsAbsurdDimensionsIsRefused() {
        assertNull(decodePage(file("bomb.png", pngHeader(100_000, 100_000))))
        assertFalse(isDecodableImage(0, 10))
        assertFalse(isDecodableImage(1 shl 16, 1 shl 16))
        assertTrue(isDecodableImage(16320, 12240))
    }

    @Test
    fun everyExifOrientationStandsUpright() {
        // Stored as red, green over blue, black; each answer lists the quarters in the same order.
        val shown =
            mapOf(
                ExifInterface.ORIENTATION_NORMAL to "RGBK",
                ExifInterface.ORIENTATION_FLIP_HORIZONTAL to "GRKB",
                ExifInterface.ORIENTATION_ROTATE_180 to "KBGR",
                ExifInterface.ORIENTATION_FLIP_VERTICAL to "BKRG",
                ExifInterface.ORIENTATION_TRANSPOSE to "RBGK",
                ExifInterface.ORIENTATION_ROTATE_90 to "BRKG",
                ExifInterface.ORIENTATION_TRANSVERSE to "KGBR",
                ExifInterface.ORIENTATION_ROTATE_270 to "GKRB",
            )

        shown.forEach { (orientation, quarters) ->
            val page = checkNotNull(decodePage(photo(orientation)))

            assertEquals("width at $orientation", if (orientation <= 4) 64 else 32, page.width)
            assertEquals("quarters at $orientation", quarters, page.quarters())
        }
    }

    @Test
    fun anImageOpensAfterItsOrientationSwapsItsSides() {
        val opened = open(photo(ExifInterface.ORIENTATION_ROTATE_90))

        assertNotNull(opened)
        assertEquals(listOf(0.5f), opened?.pageRatios)
        assertEquals(32, runBlocking { opened?.render(0, IntSize(32, 64))?.width })
    }

    @Test
    fun onlyAPartOfAPageIsDrawn() {
        assertTrue(RectF(0f, 0f, 1f, 1f).isOnPage())
        assertFalse(RectF(Float.NaN, 0f, 1f, 1f).isOnPage())
        assertFalse(RectF(0.5f, 0f, 0.5f, 1f).isOnPage())
        assertFalse(RectF(0f, 0f, 1.5f, 1f).isOnPage())
    }

    /** A 64 by 32 JPEG of four colored quarters, tagged with [orientation]. */
    private fun photo(orientation: Int): File {
        val bitmap = createBitmap(64, 32)
        listOf(Color.RED, Color.GREEN, Color.BLUE, Color.BLACK).forEachIndexed { quarter, color ->
            val left = quarter % 2 * 32
            val top = quarter / 2 * 16
            for (x in left..<left + 32) for (y in top..<top + 16) bitmap.setPixel(x, y, color)
        }
        val jpeg = ByteArrayOutputStream().also { bitmap.compress(Bitmap.CompressFormat.JPEG, 100, it) }
        val source = file("photo$orientation.jpg", jpeg.toByteArray())
        ExifInterface(source.path).apply {
            setAttribute(ExifInterface.TAG_ORIENTATION, orientation.toString())
            saveAttributes()
        }
        return source
    }

    private fun Bitmap.quarters(): String =
        listOf(1 to 1, 3 to 1, 1 to 3, 3 to 3).joinToString("") { (x, y) ->
            val pixel = getPixel(width * x / 4, height * y / 4)
            when {
                Color.red(pixel) > 200 -> "R"
                Color.green(pixel) > 200 -> "G"
                Color.blue(pixel) > 200 -> "B"
                else -> "K"
            }
        }

    private fun png(bitmap: Bitmap): ByteArray =
        ByteArrayOutputStream().also { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }.toByteArray()

    /** A PNG that says it is [width] by [height] and holds no pixels. */
    private fun pngHeader(
        width: Int,
        height: Int,
    ): ByteArray {
        val header =
            written {
                writeBytes("IHDR")
                writeInt(width)
                writeInt(height)
                // Eight bits a channel, color with alpha, no interlacing.
                write(byteArrayOf(8, 6, 0, 0, 0))
            }
        return written {
            write(byteArrayOf(-119, 80, 78, 71, 13, 10, 26, 10))
            writeInt(header.size - "IHDR".length)
            write(header)
            writeInt(CRC32().apply { update(header) }.value.toInt())
            writeInt(0)
            writeBytes("IDAT")
        }
    }

    private fun written(write: DataOutputStream.() -> Unit): ByteArray =
        ByteArrayOutputStream().also { DataOutputStream(it).write() }.toByteArray()
}
