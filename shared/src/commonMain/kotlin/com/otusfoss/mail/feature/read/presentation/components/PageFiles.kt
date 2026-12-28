package com.otusfoss.mail.feature.read.presentation.components

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import com.otusfoss.core.designsystem.mail.attachments.components.AttachmentCard
import com.otusfoss.core.designsystem.mail.attachments.components.AttachmentFile
import com.otusfoss.core.designsystem.mail.attachments.components.attachmentWord
import com.otusfoss.core.designsystem.mail.read.components.MailWord
import com.otusfoss.core.designsystem.shared.rows.components.Collapsible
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

/** The files of [page] its row names: without an invite's file, which has an item of its own. */
internal fun pageFiles(
    lines: PageLines,
    page: MailMessage,
    content: MessageContent?,
): List<MailAttachment>? {
    val invites = !lines.inJunk(page) && !lines.act.invites.missing(page.id)
    val files = content?.attachments.orEmpty()
    return (if (invites) files.withoutInvite() else files).ifEmpty { null }
}

/** The calendar file the invite's card reads. */
internal val List<MailAttachment>.invite: MailAttachment? get() = firstOrNull { it.isInvite }

/** These without the card's file and its copy, which the same invitation often carries under another name. */
internal fun List<MailAttachment>.withoutInvite(): List<MailAttachment> {
    val card = invite ?: return this
    return filterNot { it.isInvite && it.size == card.size }
}

/** The [files] of [page] as a word. Several open the [FilesCard] of the same [line]. */
internal fun filesWord(
    lines: PageLines,
    page: MailMessage,
    files: List<MailAttachment>,
    line: PageLine,
): MailWord {
    val open = lines.state.openLines
    return attachmentWord(
        lines.shown(page, files),
        sizeText(files.sumOf { it.size }),
        open.isOpen(page.id, line),
        onToggle = { open.toggle(page.id, line) },
        lines.act.files(page, files),
    )
}

/** Whether the list of several [files] of [page] is open under the row its [line] stands for. */
internal fun PageLines.showsFiles(
    page: MailMessage,
    files: List<MailAttachment>?,
    line: PageLine,
): Boolean = files != null && files.size > 1 && state.openLines.isOpen(page.id, line)

/** Several [files] of [page], a row each, while the word of the same [line] has them open. */
@Composable
internal fun FilesCard(
    lines: PageLines,
    page: MailMessage,
    files: List<MailAttachment>?,
    line: PageLine,
    modifier: Modifier = Modifier,
) {
    if (files == null) return
    Collapsible(lines.showsFiles(page, files, line)) {
        AttachmentCard(lines.shown(page, files), lines.act.files(page, files), modifier)
    }
}

private fun PageLines.shown(
    page: MailMessage,
    files: List<MailAttachment>,
): List<AttachmentFile> = files.map { it.shown(act.isKept(page, it), state.thumbnails.of(page, it)) }

/** This file as the design system shows it, with its [thumbnail] and whether it is [kept] offline. */
internal fun MailAttachment.shown(
    kept: Boolean,
    thumbnail: ImageBitmap?,
): AttachmentFile = AttachmentFile(name, detail(kept), kind().symbol, thumbnail, typeLabel())
