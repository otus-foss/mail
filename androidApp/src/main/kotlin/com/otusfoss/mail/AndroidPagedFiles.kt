package com.otusfoss.mail

import android.content.Context
import androidx.compose.ui.graphics.asImageBitmap
import com.otusfoss.mail.core.files.StoredFile
import com.otusfoss.mail.feature.read.presentation.ImagePagedFile
import com.otusfoss.mail.feature.read.presentation.PagedFile
import com.otusfoss.mail.feature.read.presentation.PagedFiles
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Reads images in Mail and PDFs apart from it, in [PdfSandboxService]. The file's first bytes say
 * which it is, not the name or the type the sender gave.
 */
class AndroidPagedFiles(
    private val context: Context,
) : PagedFiles {
    override suspend fun open(file: StoredFile): PagedFile? {
        val source = File(file.path)
        val image = withContext(Dispatchers.IO) { decodePage(source)?.let { ImagePagedFile(it.asImageBitmap()) } }
        return image
            ?: source.takeIf { withContext(Dispatchers.IO) { it.hasPdfHeader() } }?.let { openPdf(context, it) }
    }
}

/** Whether the file starts as a PDF does. Readers accept the header anywhere in the first KB. */
internal fun File.hasPdfHeader(): Boolean =
    runCatching {
        inputStream().use { input ->
            val head = ByteArray(PDF_HEADER_WITHIN)
            val read = input.read(head).coerceAtLeast(0)
            "%PDF-" in String(head, 0, read, Charsets.ISO_8859_1)
        }
    }.getOrDefault(false)

private const val PDF_HEADER_WITHIN = 1024
