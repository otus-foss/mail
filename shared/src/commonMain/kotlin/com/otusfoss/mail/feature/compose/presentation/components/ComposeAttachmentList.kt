package com.otusfoss.mail.feature.compose.presentation.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.painter.BitmapPainter
import com.otusfoss.core.designsystem.mail.attachments.components.AttachmentChip
import com.otusfoss.core.designsystem.mail.attachments.components.UploadState
import com.otusfoss.core.designsystem.mail.compose.components.EditableImage
import com.otusfoss.core.designsystem.resources.Res
import com.otusfoss.core.designsystem.resources.symbol_add_photo_alternate
import com.otusfoss.core.designsystem.shared.controls.elements.UiAction
import com.otusfoss.core.designsystem.shared.people.elements.decodeImage
import com.otusfoss.core.designsystem.theme.tokens.core.Spacing
import com.otusfoss.core.designsystem.theme.tokens.editing.ComposeTokens
import com.otusfoss.core.designsystem.theme.tokens.layout.PageTokens
import com.otusfoss.mail.core.files.UploadFailure
import com.otusfoss.mail.core.messages.domain.DraftAttachment
import com.otusfoss.mail.core.text.sizeText
import com.otusfoss.mail.feature.compose.presentation.ComposeAttachments
import com.otusfoss.mail.feature.compose.presentation.source
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * A chip for each of [files] the message carries as a file: its name and size, "Uploading…" until
 * the draft's account has it, or why it failed. An inline image shows in the body instead, with
 * the same state over it. Tapping a failed upload's chip tries again, and an image's chip offers to
 * show it in the message. ✕ removes the file.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ComposeAttachmentList(
    files: List<DraftAttachment>,
    attachments: ComposeAttachments,
    modifier: Modifier = Modifier,
) {
    val shown = files.filterNot { it.inline }
    if (shown.isEmpty()) return
    FlowRow(
        modifier
            .padding(horizontal = PageTokens.textInset)
            .padding(top = Spacing.xs, bottom = ComposeTokens.attachmentSpacing),
        horizontalArrangement = Arrangement.spacedBy(ComposeTokens.attachmentSpacing),
        verticalArrangement = Arrangement.spacedBy(ComposeTokens.attachmentSpacing),
    ) {
        shown.forEach { file ->
            val failure = attachments.failures[file.id]
            AttachmentChip(
                file.shownName,
                detail = file.status(failure, attachments) ?: sizeText(file.size),
                onRemove = { attachments.remove(file.id) },
                state = file.uploadState(failure, attachments),
                onRetry = { attachments.retry(file.id) }.takeIf { failure == UploadFailure.Failed },
                actions = if (file.image) listOf(file.inMessage(attachments)) else emptyList(),
            )
        }
    }
}

private fun DraftAttachment.inMessage(attachments: ComposeAttachments) =
    UiAction("Show in message", Res.drawable.symbol_add_photo_alternate) { attachments.showInline(id, inline = true) }

private fun DraftAttachment.uploadState(
    failure: UploadFailure?,
    attachments: ComposeAttachments,
): UploadState =
    when {
        failure != null -> UploadState.Failed
        attachments.uploading(this) -> UploadState.Uploading
        else -> UploadState.Done
    }

/** Why a file is not ready to send, or null once the draft's account has it. */
private fun DraftAttachment.status(
    failure: UploadFailure?,
    attachments: ComposeAttachments,
): String? =
    when {
        failure == UploadFailure.TooLarge -> "File is too large"
        failure != null -> "Couldn't upload"
        attachments.uploading(this) -> "Uploading…"
        else -> null
    }

/**
 * The picked image the body shows at [source], with its upload state; null until the image is
 * read, or once the app lost it.
 */
@Composable
internal fun ComposeAttachments.image(
    files: List<DraftAttachment>,
    source: String,
): EditableImage? {
    // Only the bitmap stays: a few photos' file bytes kept beside it can fill the heap.
    val bitmap by produceState<ImageBitmap?>(null, source) {
        value = bytes(source)?.let { read -> withContext(Dispatchers.Default) { decodeImage(read, SHOWN_PIXELS) } }
    }
    val painter = remember(bitmap) { bitmap?.let(::BitmapPainter) }
    val file = files.firstOrNull { it.source == source }
    if (painter == null || file == null) return null
    val failure = failures[file.id]
    return EditableImage(painter, file.shownName, file.status(failure, this), failed = failure != null)
}

/** The size Core's `rememberImage` decodes a preview at. */
private const val SHOWN_PIXELS = 2048
