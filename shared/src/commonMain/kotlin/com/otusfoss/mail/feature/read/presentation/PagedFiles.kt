package com.otusfoss.mail.feature.read.presentation

import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.unit.IntSize
import com.otusfoss.mail.core.files.StoredFile

/**
 * Reads downloaded PDFs and images for the file viewer. A mail's file comes from anybody, so a
 * platform that can reads a PDF apart from the app; see docs/storage.md.
 */
fun interface PagedFiles {
    /** The pages of [file]; null when it cannot be read, such as a damaged or password-locked one. */
    suspend fun open(file: StoredFile): PagedFile?
}

/** An open PDF, or an image as a single page, until [close]. */
interface PagedFile {
    /** Each page's width divided by its height as it is shown, in order; never empty. */
    val pageRatios: List<Float>

    /**
     * Page [index], opaque on white, filling [size] pixels. With a [part], in fractions of the page from
     * 0 to 1, only that part fills them. Null when it cannot be drawn, or when a [part] would be no
     * sharper than the page already given.
     */
    suspend fun render(
        index: Int,
        size: IntSize,
        part: Rect? = null,
    ): ImageBitmap?

    fun close()
}
