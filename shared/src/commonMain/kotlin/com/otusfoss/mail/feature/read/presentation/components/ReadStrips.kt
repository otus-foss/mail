package com.otusfoss.mail.feature.read.presentation.components

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import com.otusfoss.core.designsystem.mail.attachments.components.AttachmentFile
import com.otusfoss.core.designsystem.resources.Res
import com.otusfoss.core.designsystem.resources.symbol_archive
import com.otusfoss.core.designsystem.resources.symbol_check
import com.otusfoss.core.designsystem.resources.symbol_content_copy
import com.otusfoss.core.designsystem.resources.symbol_delete
import com.otusfoss.core.designsystem.resources.symbol_error
import com.otusfoss.core.designsystem.resources.symbol_key
import com.otusfoss.core.designsystem.resources.symbol_newspaper
import com.otusfoss.core.designsystem.resources.symbol_unsubscribe
import com.otusfoss.core.designsystem.shared.controls.elements.UiAction
import com.otusfoss.core.designsystem.shared.feedback.components.InfoStrip
import com.otusfoss.core.designsystem.shared.rows.components.Collapsible
import com.otusfoss.mail.core.codes.domain.SignInCode
import com.otusfoss.mail.core.codes.presentation.components.ONE_TIME_CODE
import com.otusfoss.mail.core.messages.domain.MailAttachment
import com.otusfoss.mail.core.messages.presentation.detail
import com.otusfoss.mail.core.messages.presentation.kind
import com.otusfoss.mail.core.messages.presentation.symbol
import com.otusfoss.mail.core.messages.presentation.typeLabel
import com.otusfoss.mail.feature.read.presentation.NewsletterStep

/**
 * A newsletter's strip at each [step]: its [title] and [subtitle] with Unsubscribe. Once
 * unsubscribed, the card goes and only "Archive [older]" stays in its place while older mail of the
 * list waits in the account; after that, or with none waiting, the strip folds away.
 */
@Composable
internal fun ReadNewsletterStrip(
    title: String,
    subtitle: String,
    step: NewsletterStep,
    older: Int,
    onUnsubscribe: () -> Unit,
    onArchive: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val subscribed = step == NewsletterStep.Subscribed
    val shown = subscribed || (step == NewsletterStep.Unsubscribed && older > 0)
    // While it folds away the strip keeps what it showed last, so with nothing to archive it stays on Unsubscribe.
    val archives = !subscribed && older > 0
    Collapsible(shown, modifier) {
        // The strip stays on screen while it folds, when a tap must not run its action again.
        val action =
            if (archives) {
                UiAction("Archive $older", Res.drawable.symbol_archive) { if (shown) onArchive() }
            } else {
                UiAction("Unsubscribe", Res.drawable.symbol_unsubscribe) { if (shown) onUnsubscribe() }
            }
        InfoStrip(Res.drawable.symbol_newspaper, title, subtitle, action, framed = !archives)
    }
}

/** This file as the design system shows it, with its [thumbnail] and whether it is [kept] offline. */
internal fun MailAttachment.shown(
    kept: Boolean,
    thumbnail: ImageBitmap?,
): AttachmentFile = AttachmentFile(name, detail(kept), kind().symbol, thumbnail, typeLabel())

/**
 * A one-time [code]'s strip: the code with Copy, then, once [copied], the code under "Copied" with
 * Delete, since the message has done its job. [onDelete] is null where the message cannot go.
 */
@Composable
internal fun ReadCodeStrip(
    code: SignInCode,
    copied: Boolean,
    onCopy: () -> Unit,
    onDelete: (() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    if (copied) {
        val delete = onDelete?.let { UiAction("Delete", Res.drawable.symbol_delete, onClick = it) }
        InfoStrip(Res.drawable.symbol_check, "Copied", code.shown, delete, modifier)
    } else {
        val copy = UiAction("Copy", Res.drawable.symbol_content_copy, onClick = onCopy)
        InfoStrip(Res.drawable.symbol_key, code.shown, ONE_TIME_CODE, copy, modifier)
    }
}

/**
 * The recipients a sent mail did not reach, by [names]: "Not delivered to Anna Berg", or "Not
 * delivered to Anna Berg and 2 others", over the receiving server's [reply] when it gave one.
 */
@Composable
internal fun ReadDeliveryStrip(
    names: List<String>,
    reply: String?,
    modifier: Modifier = Modifier,
) {
    val others =
        when (val count = names.size - 1) {
            0 -> ""
            1 -> " and 1 other"
            else -> " and $count others"
        }
    InfoStrip(Res.drawable.symbol_error, "Not delivered to ${names.first()}$others", reply, null, modifier)
}
