package com.otusfoss.mail.feature.read.presentation.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.otusfoss.core.designsystem.mail.attachments.components.ZoomPages
import com.otusfoss.mail.core.messages.domain.MailAttachment
import com.otusfoss.mail.core.messages.presentation.drawable
import com.otusfoss.mail.feature.read.presentation.PagedFile
import com.otusfoss.mail.feature.read.presentation.PagedFiles
import com.otusfoss.mail.feature.read.presentation.ViewedFile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.withContext

/** What the file viewer shows of its file. */
internal sealed interface FileDocument {
    /** The file is being read, and its page stays empty meanwhile. */
    data object Opening : FileDocument

    class Shown(
        val pages: ZoomPages,
    ) : FileDocument

    /** The file is damaged, locked, gone, or more than the app can draw. */
    data object Unreadable : FileDocument
}

/** Tells the kinds of document apart by a value that a recreated screen computes again. */
internal val FileDocument.kind: Int
    get() =
        when (this) {
            FileDocument.Opening -> 0
            is FileDocument.Shown -> 1
            FileDocument.Unreadable -> 2
        }

/**
 * Reads [viewed] with [pagedFiles] off the main thread, and closes it once the viewer that shows
 * it has left the screen, so it stays open while the viewer slides out.
 */
@Composable
internal fun rememberFileDocument(
    viewed: ViewedFile,
    pagedFiles: PagedFiles?,
): FileDocument {
    var document by remember(viewed) { mutableStateOf<FileDocument>(FileDocument.Opening) }
    LaunchedEffect(viewed, pagedFiles) {
        var paged: PagedFile? = null
        try {
            // Assigned inside, so a file opened as the viewer closes is still closed.
            withContext(Dispatchers.Default) { paged = pagedFiles?.open(viewed.stored) }
            document = paged?.let { FileDocument.Shown(it.zoomPages(viewed.file)) } ?: FileDocument.Unreadable
            awaitCancellation()
        } finally {
            paged?.close()
        }
    }
    return document
}

/** The pages of this document of [file], drawn off the main thread. */
private fun PagedFile.zoomPages(file: MailAttachment): ZoomPages {
    val count = pageRatios.size
    val image = file.drawable()
    return ZoomPages(
        pageRatios,
        describe = { if (image) file.name else "Page ${it + 1} of $count" },
        render = { index, size, part -> withContext(Dispatchers.Default) { render(index, size, part) } },
    )
}
