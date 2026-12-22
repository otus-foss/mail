package com.otusfoss.mail.feature.read.presentation.components

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import com.otusfoss.core.designsystem.mail.attachments.components.AttachmentFile
import com.otusfoss.core.designsystem.resources.Res
import com.otusfoss.core.designsystem.resources.symbol_archive
import com.otusfoss.core.designsystem.resources.symbol_error
import com.otusfoss.core.designsystem.resources.symbol_newspaper
import com.otusfoss.core.designsystem.resources.symbol_unsubscribe
import com.otusfoss.core.designsystem.shared.controls.elements.UiAction
import com.otusfoss.core.designsystem.shared.feedback.components.InfoStrip
import com.otusfoss.mail.core.messages.domain.MailAttachment
import com.otusfoss.mail.core.messages.presentation.detail
import com.otusfoss.mail.core.messages.presentation.kind
import com.otusfoss.mail.core.messages.presentation.symbol
import com.otusfoss.mail.core.messages.presentation.typeLabel
import com.otusfoss.mail.feature.read.presentation.NewsletterStep

/**
 * A newsletter's strip at each [step]: its [title] and [subtitle] with Unsubscribe. Once
 * unsubscribed, the card goes and only "Archive [older]" stays in its place while older mail of the
 * list waits in the account; after that, or with none waiting, the strip is gone.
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
    if (step == NewsletterStep.Archived || (!subscribed && older == 0)) return
    val action =
        if (subscribed) {
            UiAction("Unsubscribe", Res.drawable.symbol_unsubscribe, onClick = onUnsubscribe)
        } else {
            UiAction("Archive $older", Res.drawable.symbol_archive, onClick = onArchive)
        }
    InfoStrip(Res.drawable.symbol_newspaper, title, subtitle, action, modifier, framed = subscribed)
}

/** This file as the design system shows it, with its [thumbnail] and whether it is [kept] offline. */
internal fun MailAttachment.shown(
    kept: Boolean,
    thumbnail: ImageBitmap?,
): AttachmentFile = AttachmentFile(name, detail(kept), kind().symbol, thumbnail, typeLabel())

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
