package com.otusfoss.mail.feature.read.presentation

import android.graphics.Bitmap
import android.graphics.Color
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.unit.IntSize
import kotlinx.coroutines.runBlocking
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.GraphicsMode
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

/** An image page is reduced without aliasing, cut where it is asked, and never enlarged. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ImagePagedFileTest {
    @Test
    fun onePixelStripesBecomeAnEvenGrey() {
        listOf<(Int, Int) -> Int>({ x, _ -> x % 2 }, { _, y -> y % 2 }).forEach { stripe ->
            val file = ImagePagedFile(image(801, 403) { x, y -> if (stripe(x, y) == 0) Color.BLACK else Color.WHITE })

            val page = file.draw(IntSize(200, 100))

            assertEquals(IntSize(200, 100), page.size())
            val greys = IntArray(200 * 100).also { page.asAndroidBitmap().getPixels(it, 0, 200, 0, 0, 200, 100) }
            assertTrue(greys.all { Color.red(it) in 120..135 }, greys.map { Color.red(it) }.distinct().toString())
        }
    }

    @Test
    fun aCopyIsAtLeastTheSizeAskedAndUnderTwiceIt() {
        val file = ImagePagedFile(image(4000, 2667) { _, _ -> Color.RED })

        assertEquals(IntSize(2000, 1333), file.draw(IntSize(1080, 720)).size())
        assertEquals(IntSize(1000, 666), file.draw(IntSize(600, 400)).size())
        // The last rows of an odd height are still the picture's, not the empty bitmap's.
        assertEquals(Color.RED, file.draw(IntSize(600, 400)).pixel(500, 665))
    }

    @Test
    fun aPictureIsNeverEnlarged() {
        val picture = image(40, 20) { _, _ -> Color.RED }
        val file = ImagePagedFile(picture)

        assertSame(picture, file.draw(IntSize(400, 200)))
        assertSame(picture, file.draw(IntSize(30, 15)))
        assertNull(file.part(IntSize(400, 200), Rect(0f, 0f, 0.5f, 0.5f)))
        assertEquals(IntSize(20, 10), file.draw(IntSize(20, 10)).size())
    }

    @Test
    fun aPartIsCutWhereItIsAskedEvenBetweenPixels() {
        val square = image(401, 201) { x, y -> if (x in 200..<240 && y in 100..<140) Color.BLACK else Color.WHITE }
        val file = ImagePagedFile(square)
        file.draw(IntSize(150, 75))

        val part = assertNotNull(file.part(IntSize(200, 100), Rect(0.25f, 0.25f, 0.75f, 0.75f)))

        assertEquals(IntSize(200, 100), part.size())
        listOf(101 to 51, 137 to 87).forEach { (x, y) -> assertEquals(Color.BLACK, part.pixel(x, y), "$x, $y") }
        listOf(97 to 70, 142 to 70, 120 to 47, 120 to 92).forEach { (x, y) ->
            assertEquals(Color.WHITE, part.pixel(x, y), "$x, $y")
        }
        // The square's edge falls in the middle of this column, which a whole-pixel crop would miss.
        assertTrue(Color.red(part.pixel(99, 70)) in 100..155)
    }

    @Test
    fun aPartIsDrawnOnlyWhenItIsSharperThanThePage() {
        val file = ImagePagedFile(image(1600, 800) { _, _ -> Color.RED })
        file.draw(IntSize(100, 50))
        val quarter = Rect(0f, 0f, 0.5f, 0.5f)

        assertEquals(IntSize(100, 50), file.part(IntSize(100, 50), quarter)?.size())
        assertEquals(IntSize(800, 400), file.part(IntSize(600, 300), quarter)?.size())
        assertNull(file.part(IntSize(50, 25), quarter))
    }

    @Test
    fun aClosedFileAndASecondPageHaveNothing() {
        val file = ImagePagedFile(image(40, 20) { _, _ -> Color.RED })

        assertEquals(listOf(2f), file.pageRatios)
        assertNull(runBlocking { file.render(1, IntSize(40, 20)) })
        file.close()
        assertNull(runBlocking { file.render(0, IntSize(40, 20)) })
    }

    private fun image(
        width: Int,
        height: Int,
        color: (Int, Int) -> Int,
    ): ImageBitmap {
        val pixels = IntArray(width * height) { color(it % width, it / width) }
        return Bitmap.createBitmap(pixels, width, height, Bitmap.Config.ARGB_8888).asImageBitmap()
    }

    private fun ImagePagedFile.draw(size: IntSize): ImageBitmap = assertNotNull(runBlocking { render(0, size) })

    private fun ImagePagedFile.part(
        size: IntSize,
        part: Rect,
    ): ImageBitmap? = runBlocking { render(0, size, part) }

    private fun ImageBitmap.size() = IntSize(width, height)

    private fun ImageBitmap.pixel(
        x: Int,
        y: Int,
    ): Int = asAndroidBitmap().getPixel(x, y)
}
