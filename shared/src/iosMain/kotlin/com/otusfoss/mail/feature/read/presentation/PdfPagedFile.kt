package com.otusfoss.mail.feature.read.presentation

import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.unit.IntSize
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.convert
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import platform.CoreGraphics.CGAffineTransformMake
import platform.CoreGraphics.CGContextClipToRect
import platform.CoreGraphics.CGContextConcatCTM
import platform.CoreGraphics.CGContextDrawPDFPage
import platform.CoreGraphics.CGPDFDocumentCreateWithURL
import platform.CoreGraphics.CGPDFDocumentGetNumberOfPages
import platform.CoreGraphics.CGPDFDocumentGetPage
import platform.CoreGraphics.CGPDFDocumentIsUnlocked
import platform.CoreGraphics.CGPDFDocumentRef
import platform.CoreGraphics.CGPDFDocumentRelease
import platform.CoreGraphics.CGPDFDocumentUnlockWithPassword
import platform.CoreGraphics.CGPDFPageGetBoxRect
import platform.CoreGraphics.CGPDFPageGetRotationAngle
import platform.CoreGraphics.CGPDFPageRef
import platform.CoreGraphics.CGRectGetHeight
import platform.CoreGraphics.CGRectGetMinX
import platform.CoreGraphics.CGRectGetMinY
import platform.CoreGraphics.CGRectGetWidth
import platform.CoreGraphics.CGRectIntersection
import platform.CoreGraphics.CGRectMake
import platform.CoreGraphics.kCGPDFCropBox
import platform.CoreGraphics.kCGPDFMediaBox

/**
 * A PDF through CoreGraphics, which reads the file as its pages are asked for. One page is drawn at a
 * time, and [close] releases the document once no drawing holds it.
 */
@OptIn(ExperimentalForeignApi::class)
internal class PdfPagedFile private constructor(
    private val document: CGPDFDocumentRef,
    pageCount: Int,
) : PagedFile {
    private val lock = Mutex()
    private val closed = MutableStateFlow(false)

    override val pageRatios: List<Float> =
        List(pageCount) { index ->
            page(index)
                ?.let(::pageBox)
                ?.let { pageRatio((it.shownWidth / it.shownHeight).toFloat()) }
                ?: 1f
        }

    override suspend fun render(
        index: Int,
        size: IntSize,
        part: Rect?,
    ): ImageBitmap? =
        withContext(Dispatchers.Default) {
            lock.withLock { if (closed.value) null else draw(index, size, part ?: WHOLE_PAGE) }
        }

    /** Returns at once: a drawing may still run, and the main thread must not wait for it. */
    override fun close() {
        if (!closed.compareAndSet(expect = false, update = true)) return
        CoroutineScope(Dispatchers.Default).launch { lock.withLock { CGPDFDocumentRelease(document) } }
    }

    private fun draw(
        index: Int,
        size: IntSize,
        part: Rect,
    ): ImageBitmap? {
        val bounded = size.boundedForBitmap()
        val shown = part.onPage()
        val page = if (index in pageRatios.indices) page(index) else null
        val box = page?.let(::pageBox)
        if (bounded == null || shown == null || box == null) return null
        val turned = pageTransform(box, pageFrame(bounded, shown))
        return whiteBitmap(bounded) { context ->
            CGContextConcatCTM(
                context,
                CGAffineTransformMake(turned.a, turned.b, turned.c, turned.d, turned.tx, turned.ty),
            )
            CGContextClipToRect(context, CGRectMake(box.left, box.bottom, box.width, box.height))
            CGContextDrawPDFPage(context, page)
        }
    }

    /** CoreGraphics counts pages from 1, and the document owns the page. */
    private fun page(index: Int): CGPDFPageRef? = CGPDFDocumentGetPage(document, (index + 1).convert())

    companion object {
        /** Null for a damaged, password-locked, or empty file. */
        fun open(path: String): PdfPagedFile? {
            val document = withFileUrl(path) { CGPDFDocumentCreateWithURL(it) } ?: return null
            // A PDF that only restricts printing or copying opens with the empty password.
            val unlocked = CGPDFDocumentIsUnlocked(document) || CGPDFDocumentUnlockWithPassword(document, "")
            // The file states its own page count, so it is bounded before a list is made of it.
            val pages = if (unlocked) CGPDFDocumentGetNumberOfPages(document).toLong() else 0L
            return if (pages > 0L) {
                PdfPagedFile(document, pages.coerceAtMost(MAX_PAGES.toLong()).toInt())
            } else {
                CGPDFDocumentRelease(document)
                null
            }
        }
    }
}

/** The part of [page] that is shown: its crop box within its media box; null when that is empty. */
@OptIn(ExperimentalForeignApi::class)
private fun pageBox(page: CGPDFPageRef): PageBox? {
    val shown =
        CGRectIntersection(
            CGPDFPageGetBoxRect(page, kCGPDFCropBox),
            CGPDFPageGetBoxRect(page, kCGPDFMediaBox),
        )
    val width = CGRectGetWidth(shown)
    val height = CGRectGetHeight(shown)
    if (!(width > 0.0 && height > 0.0)) return null
    return PageBox(
        left = CGRectGetMinX(shown),
        bottom = CGRectGetMinY(shown),
        width = width,
        height = height,
        rotation = CGPDFPageGetRotationAngle(page),
    )
}

/** This part of a page, pulled back onto it where rounding put it outside; null when nothing is left. */
private fun Rect.onPage(): Rect? =
    Rect(left.coerceIn(0f, 1f), top.coerceIn(0f, 1f), right.coerceIn(0f, 1f), bottom.coerceIn(0f, 1f))
        .takeIf { it.left < it.right && it.top < it.bottom }

/** Where the whole page lies when [part] of it, counted from its top left, fills a bitmap of [size]. */
private fun pageFrame(
    size: IntSize,
    part: Rect,
): PageFrame {
    val width = size.width / part.width.toDouble()
    val height = size.height / part.height.toDouble()
    return PageFrame(left = -part.left * width, bottom = (part.bottom - 1) * height, width = width, height = height)
}

private val WHOLE_PAGE = Rect(0f, 0f, 1f, 1f)
