package com.otusfoss.mail

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.unit.IntSize
import com.otusfoss.mail.core.files.StoredFile
import com.otusfoss.mail.feature.read.presentation.PagedFile
import com.otusfoss.mail.feature.read.presentation.PagedFiles
import java.util.concurrent.CopyOnWriteArrayList

/**
 * Reads every PDF as [pdfPages] copies of a demo exhibition ticket and every image as a wide photo,
 * unless not [readable]. [opened] names each file read, and [open] those not yet closed.
 */
internal class ScreenPages : PagedFiles {
    var readable = true
    var pdfPages = 3
    val opened = CopyOnWriteArrayList<String>()
    val open = CopyOnWriteArrayList<String>()

    private val ticket by lazy {
        checkNotNull(javaClass.getResourceAsStream("/ticket-page.png")).use(BitmapFactory::decodeStream)
    }
    private val photo by lazy { twoTonePhoto().let { BitmapFactory.decodeByteArray(it, 0, it.size) } }

    override suspend fun open(file: StoredFile): PagedFile? {
        if (!readable) return null
        opened += file.name
        open += file.name
        val pdf = file.type == "application/pdf"
        return Pages(file.name, if (pdf) ticket else photo, if (pdf) pdfPages else 1)
    }

    private inner class Pages(
        private val name: String,
        private val page: Bitmap,
        count: Int,
    ) : PagedFile {
        override val pageRatios = List(count) { page.width.toFloat() / page.height }

        override suspend fun render(
            index: Int,
            size: IntSize,
            part: Rect?,
        ): ImageBitmap {
            val drawn = Bitmap.createBitmap(size.width, size.height, Bitmap.Config.ARGB_8888)
            val shown = part ?: Rect(0f, 0f, 1f, 1f)
            val scaleX = size.width / shown.width
            val scaleY = size.height / shown.height
            val whole = RectF(-shown.left * scaleX, -shown.top * scaleY, 0f, 0f)
            whole.right = whole.left + scaleX
            whole.bottom = whole.top + scaleY
            Canvas(drawn).drawBitmap(page, null, whole, Paint(Paint.FILTER_BITMAP_FLAG))
            return drawn.asImageBitmap()
        }

        override fun close() {
            open -= name
        }
    }
}
