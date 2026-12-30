package com.otusfoss.mail

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.RectF
import androidx.core.graphics.createBitmap
import androidx.exifinterface.media.ExifInterface
import com.otusfoss.mail.feature.read.presentation.MAX_SIDE
import java.io.File
import kotlin.math.roundToInt

/**
 * The image in [file], upright, on white, and at most [MAX_SIDE] a side; null when the platform
 * cannot decode it. It decodes from the file, so a large one is never read into memory whole.
 */
internal fun decodePage(file: File): Bitmap? =
    runCatching {
        val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        file.decode(options)
        if (!isDecodableImage(options.outWidth, options.outHeight)) return@runCatching null
        options.inJustDecodeBounds = false
        options.inSampleSize = sampleSize(options.outWidth, options.outHeight)
        file.decode(options)?.upright(exifOrientation(file))
    }.getOrNull()

/** From a stream, because `decodeFile` writes the path of a file that is gone to the log. */
private fun File.decode(options: BitmapFactory.Options): Bitmap? =
    inputStream().use { BitmapFactory.decodeStream(it, null, options) }

/** Core's limit for decoding an image, about 268 million pixels. */
internal fun isDecodableImage(
    width: Int,
    height: Int,
): Boolean = width > 0 && height > 0 && width.toLong() * height <= MAX_IMAGE_PIXELS

/** The power of two that brings an image of this size within [MAX_SIDE]. */
internal fun sampleSize(
    width: Int,
    height: Int,
): Int = generateSequence(1) { it * 2 }.first { maxOf(width, height) / it <= MAX_SIDE }

/** How an image stored with the EXIF [orientation] has to be turned and mirrored to stand upright. */
private fun orientationMatrix(orientation: Int): Matrix {
    val degrees =
        when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_180, ExifInterface.ORIENTATION_FLIP_VERTICAL -> HALF_TURN
            ExifInterface.ORIENTATION_ROTATE_90, ExifInterface.ORIENTATION_TRANSPOSE -> QUARTER_TURN
            ExifInterface.ORIENTATION_ROTATE_270, ExifInterface.ORIENTATION_TRANSVERSE -> HALF_TURN + QUARTER_TURN
            else -> 0f
        }
    val mirrored =
        when (orientation) {
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL, ExifInterface.ORIENTATION_FLIP_VERTICAL -> true
            ExifInterface.ORIENTATION_TRANSPOSE, ExifInterface.ORIENTATION_TRANSVERSE -> true
            else -> false
        }
    return Matrix().apply {
        setRotate(degrees)
        if (mirrored) postScale(-1f, 1f)
    }
}

/** An image whose EXIF data cannot be read is taken as upright. */
private fun exifOrientation(file: File): Int =
    runCatching {
        file.inputStream().use {
            ExifInterface(it).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
        }
    }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)

/** This bitmap turned as [orientation] says and laid on white; itself when it needs neither. */
private fun Bitmap.upright(orientation: Int): Bitmap {
    val turn = orientationMatrix(orientation)
    // A 16-bit image decodes at twice the memory, so it is copied down too.
    if (turn.isIdentity && !hasAlpha() && config == Bitmap.Config.ARGB_8888) return this
    val bounds = RectF(0f, 0f, width.toFloat(), height.toFloat()).also { turn.mapRect(it) }
    turn.postTranslate(-bounds.left, -bounds.top)
    val page = createBitmap(bounds.width().roundToInt(), bounds.height().roundToInt())
    Canvas(page).apply {
        drawColor(Color.WHITE)
        drawBitmap(this@upright, turn, null)
    }
    recycle()
    return page
}

private const val MAX_IMAGE_PIXELS = 1L shl 28
private const val QUARTER_TURN = 90f
private const val HALF_TURN = 180f
