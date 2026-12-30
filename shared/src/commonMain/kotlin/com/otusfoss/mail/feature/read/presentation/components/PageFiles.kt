package com.otusfoss.mail.feature.read.presentation.components

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.ImageBitmap
import com.otusfoss.core.designsystem.mail.attachments.components.AttachmentFile
import com.otusfoss.core.designsystem.mail.attachments.components.AttachmentRows
import com.otusfoss.core.designsystem.mail.attachments.components.attachmentWord
import com.otusfoss.core.designsystem.mail.read.components.MailWord
import com.otusfoss.mail.core.messages.domain.MailAttachment
import com.otusfoss.mail.core.messages.domain.MailMessage
import com.otusfoss.mail.core.messages.domain.MessageContent
import com.otusfoss.mail.core.messages.domain.isInvite
import com.otusfoss.mail.core.messages.presentation.detail
import com.otusfoss.mail.core.messages.presentation.kind
import com.otusfoss.mail.core.messages.presentation.symbol
import com.otusfoss.mail.core.messages.presentation.typeLabel
import com.otusfoss.mail.core.text.sizeText
import com.otusfoss.mail.feature.read.presentation.OpenPart
import com.otusfoss.mail.feature.read.presentation.isOpen
import com.otusfoss.mail.feature.read.presentation.toggle

/** The files of [page] its row names: without an invite's file, which has an item of its own. */
internal fun pageFiles(
    lines: PageLines,
    page: MailMessage,
    content: MessageContent?,
): List<MailAttachment>? {
    val invites = !lines.inJunk(page) && !lines.act.invites.missing(page.id)
    return content?.attachments?.filterNot { invites && it.isInvite }?.ifEmpty { null }
}

/** The [files] of [page] as a word. Several open the [PageFileRows] above it. */
internal fun filesWord(
    lines: PageLines,
    page: MailMessage,
    files: List<MailAttachment>,
): MailWord {
    val open = lines.state.isOpen(page.id, OpenPart.Kind.Files)
    return attachmentWord(
        lines.attachments(page, files),
        sizeText(files.sumOf { it.size }),
        open,
        onToggle = { lines.state.toggle(page.id, OpenPart.Kind.Files) },
        lines.act.files(page, files),
        pulls = OpenPart(page.id, OpenPart.Kind.Files).takeUnless { open },
    )
}

/** Several [files] of [page], a row each. */
@Composable
internal fun PageFileRows(
    lines: PageLines,
    page: MailMessage,
    files: List<MailAttachment>,
) = AttachmentRows(lines.attachments(page, files), lines.act.files(page, files))

private fun PageLines.attachments(
    page: MailMessage,
    files: List<MailAttachment>,
): List<AttachmentFile> = files.map { it.shown(act.isKept(page, it), state.thumbnails.of(page, it)) }

/** This file as the design system shows it, with its [thumbnail] and whether it is [kept] offline. */
internal fun MailAttachment.shown(
    kept: Boolean,
    thumbnail: ImageBitmap?,
): AttachmentFile = AttachmentFile(name, detail(kept), kind().symbol, thumbnail, typeLabel())
