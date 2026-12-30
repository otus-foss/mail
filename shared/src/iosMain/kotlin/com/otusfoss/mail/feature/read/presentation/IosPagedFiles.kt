package com.otusfoss.mail.feature.read.presentation

import com.otusfoss.mail.core.files.StoredFile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Reads a downloaded PDF through CoreGraphics and an image through ImageIO, chosen by the file's first
 * bytes rather than the type the sender gave. iOS gives an app no isolated process for this, so both
 * read the file inside the app's own sandbox.
 */
class IosPagedFiles : PagedFiles {
    override suspend fun open(file: StoredFile): PagedFile? {
        var opened: PagedFile? = null
        var handedOver = false
        try {
            withContext(Dispatchers.Default) {
                opened =
                    when (fileKind(file.path)) {
                        FileKind.Pdf -> PdfPagedFile.open(file.path)
                        FileKind.Image -> decodeImagePage(file.path)?.let(::ImagePagedFile)
                        null -> null
                    }
            }
            handedOver = true
        } finally {
            // A viewer that left while the file was read gets nothing it could close.
            if (!handedOver) opened?.close()
        }
        return opened
    }
}
