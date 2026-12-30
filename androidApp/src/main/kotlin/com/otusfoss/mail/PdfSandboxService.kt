package com.otusfoss.mail

import android.app.Service
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.RectF
import android.graphics.pdf.PdfRenderer
import android.os.IBinder
import android.os.ParcelFileDescriptor
import androidx.compose.ui.unit.IntSize
import androidx.core.graphics.createBitmap
import com.otusfoss.mail.feature.read.presentation.MAX_PAGES
import com.otusfoss.mail.feature.read.presentation.boundedForBitmap
import com.otusfoss.mail.feature.read.presentation.pageRatio

/**
 * Reads PDFs with the platform's [PdfRenderer] in an isolated process, which has no network, no
 * permissions and no app files, so it gets each file already open. A file that crashes or hangs the
 * renderer takes only that process with it, and Android ends the process once Mail unbinds.
 */
class PdfSandboxService : Service() {
    /** A renderer for each binding, so two files never share one. */
    override fun onBind(intent: Intent): IBinder = PdfSandbox()
}

/**
 * One open PDF. A [PdfRenderer] holds one page at a time, so the calls take turns. Whatever the
 * file makes the renderer throw becomes an empty answer.
 */
private class PdfSandbox : IPdfSandbox.Stub() {
    private var renderer: PdfRenderer? = null

    @Synchronized
    override fun open(file: ParcelFileDescriptor): Int {
        // A damaged file throws an IOException and a password-protected one a SecurityException.
        val opened = runCatching { PdfRenderer(file) }.getOrNull()
        if (opened == null) file.close()
        renderer = opened
        return opened?.pageCount?.coerceAtMost(MAX_PAGES) ?: 0
    }

    @Synchronized
    override fun ratios(first: Int): FloatArray {
        val document = renderer
        val pages = document?.pageCount?.coerceAtMost(MAX_PAGES) ?: 0
        if (document == null || first !in 0..<pages) return FloatArray(0)
        return FloatArray(minOf(RATIO_BATCH, pages - first)) { document.ratio(first + it) }
    }

    @Synchronized
    override fun render(
        index: Int,
        width: Int,
        height: Int,
        part: RectF?,
    ): Bitmap? {
        val size = IntSize(width, height).boundedForBitmap()
        if (size == null || part?.isOnPage() == false) return null
        return runCatching { renderer?.openPage(index)?.use { it.draw(size, part) } }.getOrNull()
    }
}

/** The shape of page [index]; a page that cannot be read is square, and draws as nothing. */
private fun PdfRenderer.ratio(index: Int): Float =
    runCatching { openPage(index).use { pageRatio(it.width.toFloat() / it.height) } }.getOrDefault(1f)

/** This page on white, its [part] or all of it filling [size]. */
private fun PdfRenderer.Page.draw(
    size: IntSize,
    part: RectF?,
): Bitmap {
    val shown = part ?: RectF(0f, 0f, 1f, 1f)
    // The matrix maps the page, in points, to the bitmap's pixels.
    val points = RectF(shown.left * width, shown.top * height, shown.right * width, shown.bottom * height)
    val pixels = RectF(0f, 0f, size.width.toFloat(), size.height.toFloat())
    val bitmap = createBitmap(size.width, size.height)
    bitmap.eraseColor(Color.WHITE)
    render(
        bitmap,
        null,
        Matrix().apply { setRectToRect(points, pixels, Matrix.ScaleToFit.FILL) },
        PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY,
    )
    return bitmap
}
