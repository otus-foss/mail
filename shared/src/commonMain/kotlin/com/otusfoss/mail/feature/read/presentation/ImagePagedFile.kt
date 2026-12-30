package com.otusfoss.mail.feature.read.presentation

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.unit.IntSize
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.concurrent.Volatile

private val WholePage = Rect(0f, 0f, 1f, 1f)

/**
 * A decoded picture as a file of one page. A draw that shrinks a bitmap a lot reads only four of its
 * pixels for each one it writes, which leaves ragged text and false patterns. So [render] halves the
 * picture, which averages every pixel, for as long as the result still fills the size asked for. It
 * never enlarges, and it keeps no copy of what it answers.
 */
class ImagePagedFile(
    image: ImageBitmap,
) : PagedFile {
    override val pageRatios = listOf(pageRatio(image.width.toFloat() / image.height))

    // Dropped on close and left to the collector, since the screen may still be drawing it.
    @Volatile
    private var picture: ImageBitmap? = image

    /** How many of the picture's pixels, along each side, the last page bitmap has in one. */
    @Volatile
    private var pageReduction = Int.MAX_VALUE

    override suspend fun render(
        index: Int,
        size: IntSize,
        part: Rect?,
    ): ImageBitmap? {
        val image = picture?.takeIf { index == 0 } ?: return null
        return withContext(Dispatchers.Default) { image.draw(size, part) }
    }

    override fun close() {
        picture = null
    }

    /** Null for a part that would be no sharper than the page bitmap. */
    private fun ImageBitmap.draw(
        size: IntSize,
        part: Rect?,
    ): ImageBitmap? {
        val region = (part ?: WholePage).scaled(width, height)
        val reduction = reductionFor(region, size)
        if (part == null) pageReduction = reduction
        return if (part != null && reduction >= pageReduction) null else reducedBy(reduction).cut(region / reduction)
    }
}

/** The largest power of two that [region] can be divided by and still fill [size]. */
private fun reductionFor(
    region: Rect,
    size: IntSize,
): Int {
    val (width, height) = size.width.coerceAtLeast(1) to size.height.coerceAtLeast(1)
    return generateSequence(1) { it * 2 }.first { region.width / (it * 2) < width || region.height / (it * 2) < height }
}

/** Halves this picture until one pixel stands for [reduction] of its own along each side. */
private fun ImageBitmap.reducedBy(reduction: Int): ImageBitmap =
    (0 until reduction.countTrailingZeroBits()).fold(this) { image, _ -> image.halved() }

/** Each pixel the average of exactly four. An odd last row or column is left to [cut]'s edge. */
private fun ImageBitmap.halved(): ImageBitmap {
    val half = IntSize((width / 2).coerceAtLeast(1), (height / 2).coerceAtLeast(1))
    return drawn(Rect(0f, 0f, half.width * 2f, half.height * 2f), half)
}

private fun Rect.scaled(
    x: Int,
    y: Int,
) = Rect(left * x, top * y, right * x, bottom * y)

private operator fun Rect.div(by: Int) = Rect(left / by, top / by, right / by, bottom / by)

/** [region] of this bitmap at its own resolution, or this bitmap when that is all of it. */
private fun ImageBitmap.cut(region: Rect): ImageBitmap {
    val size = IntSize(region.width.toInt().coerceAtLeast(1), region.height.toInt().coerceAtLeast(1))
    val whole = region == Rect(0f, 0f, width.toFloat(), height.toFloat())
    return if (whole) this else drawn(region, size)
}

/**
 * [region] of this bitmap drawn into one of [size], with the edges placed exactly where the region has
 * them, between pixels too. A region that ends past the bitmap repeats its last pixels there.
 */
private fun ImageBitmap.drawn(
    region: Rect,
    size: IntSize,
): ImageBitmap {
    val result = ImageBitmap(size.width, size.height, hasAlpha = false, colorSpace = colorSpace)
    val canvas = Canvas(result)
    // No antialiasing, which would blend the outer pixels with the empty bitmap.
    val paint =
        Paint().apply {
            filterQuality = FilterQuality.Low
            isAntiAlias = false
        }
    canvas.scale(size.width / region.width, size.height / region.height)
    canvas.translate(-region.left, -region.top)
    if (region.right > width || region.bottom > height) {
        canvas.drawImageRect(this, dstSize = IntSize(width + 2, height + 2), paint = paint)
    }
    canvas.drawImage(this, Offset.Zero, paint)
    return result
}
