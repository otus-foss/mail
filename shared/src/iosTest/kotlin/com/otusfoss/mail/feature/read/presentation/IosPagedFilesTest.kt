package com.otusfoss.mail.feature.read.presentation

import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.unit.IntSize
import com.otusfoss.mail.core.files.StoredFile
import kotlinx.coroutines.test.runTest
import kotlinx.io.buffered
import kotlinx.io.files.Path
import kotlinx.io.files.SystemFileSystem
import platform.Foundation.NSTemporaryDirectory
import platform.Foundation.NSUUID
import kotlin.io.encoding.Base64
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class IosPagedFilesTest {
    private val written = mutableListOf<Path>()

    @AfterTest
    fun cleanUp() = written.forEach { SystemFileSystem.delete(it, mustExist = false) }

    @Test
    fun theFirstBytesSayWhatAFileIs() {
        assertEquals(FileKind.Pdf, fileKind("%PDF-1.7".encodeToByteArray()))
        assertEquals(FileKind.Pdf, fileKind("junk\n%PDF-1.4".encodeToByteArray()))
        assertEquals(FileKind.Image, fileKind(Base64.decode(TRANSPARENT_PNG)))
        assertNull(fileKind("PK\u0003\u0004".encodeToByteArray()))
        assertNull(fileKind(ByteArray(0)))
    }

    @Test
    fun aBrokenFileDoesNotOpen() =
        runTest {
            assertNull(open(ByteArray(0)))
            assertNull(open("%PDF-1.7 and nothing else".encodeToByteArray()))
            assertNull(open(Base64.decode(TRANSPARENT_PNG).copyOf(PNG_SIGNATURE)))
            assertNull(open("plain text".encodeToByteArray()))
        }

    /** The black square is at the page's bottom left, so turning the page moves it round the corners. */
    @Test
    fun aPageIsCroppedAndTurnedAsTheFileSays() =
        runTest {
            val corners = mapOf(0 to (0 to 1), 90 to (0 to 0), 180 to (1 to 0), 270 to (1 to 1), -90 to (1 to 1))
            corners.forEach { (rotation, corner) ->
                val file = assertNotNull(open(pdf(rotation)))
                val sideways = rotation % 180 != 0
                assertEquals(listOf(if (sideways) 0.5f else 2f), file.pageRatios, "ratio at $rotation")
                val size = if (sideways) IntSize(100, 200) else IntSize(200, 100)
                val pixels = assertNotNull(file.render(0, size)).toPixelMap()
                val (right, bottom) = corner
                listOf(0, 1).forEach { x ->
                    listOf(0, 1).forEach { y ->
                        val expected = if (x == right && y == bottom) Color.Black else Color.White
                        val seen = pixels[5 + x * (size.width - 10), 5 + y * (size.height - 10)]
                        assertEquals(expected, seen, "corner $x, $y at $rotation")
                    }
                }
                file.close()
            }
        }

    @Test
    fun aTransparentImageShowsWhiteAndHasNoSharperPart() =
        runTest {
            val file = assertNotNull(open(Base64.decode(TRANSPARENT_PNG)))
            assertEquals(listOf(2f), file.pageRatios)
            val pixels = assertNotNull(file.render(0, IntSize(20, 10))).toPixelMap()
            assertEquals(Color.White, pixels[0, 0])
            assertNull(file.render(0, IntSize(20, 10), Rect(0f, 0f, 0.5f, 0.5f)))
            file.close()
            assertNull(file.render(0, IntSize(20, 10)))
        }

    private suspend fun open(bytes: ByteArray): PagedFile? {
        val path = Path(NSTemporaryDirectory(), NSUUID().UUIDString)
        written += path
        SystemFileSystem.sink(path).buffered().use { it.write(bytes) }
        return IosPagedFiles().open(StoredFile(path.toString(), "file", "", bytes.size.toLong(), kept = false))
    }

    /** One page whose crop box is 200 by 100 points, away from the origin, turned by [rotation]. */
    private fun pdf(rotation: Int): ByteArray {
        val content = "10 20 40 40 re f"
        val page =
            "<< /Type /Page /Parent 2 0 R /MediaBox [0 0 300 300] /CropBox [10 20 210 120] " +
                "/Rotate $rotation /Resources << >> /Contents 4 0 R >>"
        val objects =
            listOf(
                "<< /Type /Catalog /Pages 2 0 R >>",
                "<< /Type /Pages /Kids [3 0 R] /Count 1 >>",
                page,
                "<< /Length ${content.length} >>\nstream\n$content\nendstream",
            )
        return buildString {
            append("%PDF-1.4\n")
            val offsets =
                objects.mapIndexed { index, body ->
                    val offset = length
                    append("${index + 1} 0 obj\n$body\nendobj\n")
                    offset
                }
            val table = length
            append("xref\n0 ${objects.size + 1}\n0000000000 65535 f \n")
            offsets.forEach { append("${it.toString().padStart(10, '0')} 00000 n \n") }
            append("trailer\n<< /Size ${objects.size + 1} /Root 1 0 R >>\nstartxref\n$table\n%%EOF")
        }.encodeToByteArray()
    }
}

private const val PNG_SIGNATURE = 8

/** Two by one pixels, both fully transparent. */
private const val TRANSPARENT_PNG =
    "iVBORw0KGgoAAAANSUhEUgAAAAIAAAABCAYAAAD0In+KAAAAC0lEQVR4nGNggAIAAAkAAftSuKkAAAAASUVORK5CYII="
