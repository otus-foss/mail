package com.otusfoss.mail.feature.read.presentation.components

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.ImageBitmap
import com.otusfoss.core.designsystem.mail.attachments.components.AttachmentFile
import com.otusfoss.core.designsystem.mail.attachments.components.AttachmentsLine
import com.otusfoss.mail.core.messages.domain.MailAttachment
import com.otusfoss.mail.core.messages.domain.MailMessage
import com.otusfoss.mail.core.messages.domain.MessageContent
import com.otusfoss.mail.core.messages.domain.isInvite
import com.otusfoss.mail.core.messages.presentation.detail
import com.otusfoss.mail.core.messages.presentation.kind
import com.otusfoss.mail.core.messages.presentation.symbol
import com.otusfoss.mail.core.messages.presentation.typeLabel
import com.otusfoss.mail.core.text.sizeText
import com.otusfoss.mail.feature.read.presentation.PageLine

/** The files of [page] its line shows: without an invite's file, which has a line of its own. */
internal fun pageFiles(
    lines: PageLines,
    page: MailMessage,
    content: MessageContent?,
): List<MailAttachment>? {
    val invites = !lines.inJunk(page) && !lines.act.invites.missing(page.id)
    return content?.attachments?.filterNot { invites && it.isInvite }?.ifEmpty { null }
}

/** The [files] of [page] in one line, which opens into a row each. */
@Composable
internal fun FilesLine(
    lines: PageLines,
    page: MailMessage,
    files: List<MailAttachment>,
) {
    val state = lines.state
    val act = lines.act
    AttachmentsLine(
        files.map { it.shown(act.isKept(page, it), state.thumbnails.of(page, it)) },
        sizeText(files.sumOf { it.size }),
        open = state.openLines.isOpen(page.id, PageLine.Files),
        onToggle = { state.openLines.toggle(page.id, PageLine.Files) },
        actions = act.files(page, files),
    )
}

/** This file as the design system shows it, with its [thumbnail] and whether it is [kept] offline. */
internal fun MailAttachment.shown(
    kept: Boolean,
    thumbnail: ImageBitmap?,
): AttachmentFile = AttachmentFile(name, detail(kept), kind().symbol, thumbnail, typeLabel())
