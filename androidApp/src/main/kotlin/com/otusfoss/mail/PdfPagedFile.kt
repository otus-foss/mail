package com.otusfoss.mail

import android.content.Context
import android.graphics.Bitmap
import android.graphics.RectF
import android.os.ParcelFileDescriptor
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.unit.IntSize
import com.otusfoss.mail.feature.read.presentation.MAX_PAGES
import com.otusfoss.mail.feature.read.presentation.MAX_PAGE_PIXELS
import com.otusfoss.mail.feature.read.presentation.MAX_SIDE
import com.otusfoss.mail.feature.read.presentation.PagedFile
import com.otusfoss.mail.feature.read.presentation.boundedForBitmap
import com.otusfoss.mail.feature.read.presentation.pageRatio
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File

/**
 * A PDF held open in a sandbox of its own. Android may end that process while Mail lives on, such as
 * while another app is in front, so a render that finds it gone opens the file in a new one. A
 * running sandbox draws even after the file is deleted; a new one needs the file.
 */
internal class PdfPagedFile(
    private val context: Context,
    private val file: File,
    override val pageRatios: List<Float>,
    private var sandbox: PdfSandboxConnection,
) : PagedFile {
    private val turn = Mutex()

    /** Guarded by this, like each change of [sandbox], so none is bound after [close]. */
    private var closed = false

    /** Pages whose drawing crashed or hung a sandbox, as it would the next one. Guarded by [turn]. */
    private val fatal = mutableSetOf<Int>()

    override suspend fun render(
        index: Int,
        size: IntSize,
        part: Rect?,
    ): ImageBitmap? {
        val bounded = size.boundedForBitmap()
        val shown = part?.onPage()
        if (index !in pageRatios.indices || bounded == null || shown?.isOnPage() == false) return null
        return turn
            .withLock {
                withContext(Dispatchers.IO) {
                    draw(index) { it.render(index, bounded.width, bounded.height, shown) }
                }
            }?.takeIf { it.fitsAPage() }
            ?.asImageBitmap()
    }

    @Synchronized
    override fun close() {
        closed = true
        sandbox.close()
    }

    /** What [ask] draws of page [index], unless that page took a sandbox down before. */
    private suspend fun draw(
        index: Int,
        ask: (IPdfSandbox) -> Bitmap?,
    ): Bitmap? {
        if (index in fatal) return null
        val live = sandbox.takeIf { it.isAlive() } ?: reopened()
        var page: Bitmap? = null
        try {
            page = live?.call(ask)
        } finally {
            // Also when the caller has given up meanwhile. It was alive, so this page ended it.
            if (page == null && live?.isClosed == true) fatal += index
        }
        return page
    }

    /** A new sandbox with the file open in it; null when the file no longer opens as it first did. */
    private suspend fun reopened(): PdfSandboxConnection? {
        val fresh = newSandbox()
        var ready = false
        try {
            ready = fresh?.pageCount(file) == pageRatios.size
        } finally {
            // Also when cancelled, which would leave a sandbox without a file in it.
            if (!ready) fresh?.close()
        }
        return fresh?.takeIf { ready }
    }

    /** Ends the last sandbox and binds the next; null once closed or when the file is gone. */
    @Synchronized
    private fun newSandbox(): PdfSandboxConnection? {
        sandbox.close()
        if (closed || !file.isFile) return null
        sandbox = PdfSandboxConnection(context)
        sandbox.bind()
        return sandbox
    }
}

/** Opens [file] in a new sandbox; null when it cannot be read. Cancelling ends the sandbox. */
internal suspend fun openPdf(
    context: Context,
    file: File,
): PdfPagedFile? {
    val sandbox = PdfSandboxConnection(context)
    var opened: PdfPagedFile? = null
    try {
        sandbox.bind()
        opened =
            coroutineScope {
                val reading = async(Dispatchers.IO) { sandbox.pageShapes(file) }
                try {
                    reading.await().takeIf { it.isNotEmpty() }?.let { PdfPagedFile(context, file, it, sandbox) }
                } finally {
                    // Cancelled while the sandbox still reads, which only ending it can stop.
                    if (!reading.isCompleted) sandbox.close()
                }
            }
        return opened
    } finally {
        // Also when cancelled after the reading, since a scope then throws instead of returning.
        if (opened == null) sandbox.close()
    }
}

/** Opens [file] in this sandbox and counts its pages; null when either fails. */
private suspend fun PdfSandboxConnection.pageCount(file: File): Int? =
    runCatching { ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY) }
        .getOrNull()
        ?.use { descriptor -> call { it.open(descriptor) } }
        ?.coerceAtMost(MAX_PAGES)

/** The shape of each page of [file], asked for in batches; empty when it cannot be read. */
private suspend fun PdfSandboxConnection.pageShapes(file: File): List<Float> {
    val pages = pageCount(file) ?: 0
    return (0..<pages step RATIO_BATCH)
        .flatMap { first -> call { it.ratios(first) }?.asList() ?: return emptyList() }
        .take(pages)
        .map(::pageRatio)
}

/** This part of a page, pulled back onto it where rounding put it outside. */
private fun Rect.onPage(): RectF =
    RectF(left.coerceIn(0f, 1f), top.coerceIn(0f, 1f), right.coerceIn(0f, 1f), bottom.coerceIn(0f, 1f))

/** The sandbox is not trusted to have kept to the limits. */
private fun Bitmap.fitsAPage(): Boolean = maxOf(width, height) <= MAX_SIDE && width.toLong() * height <= MAX_PAGE_PIXELS
