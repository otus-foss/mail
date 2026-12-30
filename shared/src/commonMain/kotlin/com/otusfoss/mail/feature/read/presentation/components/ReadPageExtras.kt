package com.otusfoss.mail.feature.read.presentation.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalUriHandler
import com.otusfoss.core.designsystem.shared.controls.elements.openLink
import com.otusfoss.core.designsystem.shared.feedback.components.ToastMessage
import com.otusfoss.mail.core.messages.domain.BlockOutcome
import com.otusfoss.mail.core.messages.domain.MailMessage
import com.otusfoss.mail.core.messages.domain.inJunk
import com.otusfoss.mail.core.messages.domain.isOwn
import com.otusfoss.mail.core.messages.presentation.actions.ActionSwitch
import com.otusfoss.mail.core.messages.presentation.actions.PageExtras
import com.otusfoss.mail.feature.read.presentation.ReadContext
import com.otusfoss.mail.feature.read.presentation.ReadState

/**
 * What the Read view's lines do, with links opening through the platform's handler, and PDFs and
 * images opening in the viewer over the mail of [state].
 */
@Composable
internal fun rememberLineActions(
    read: ReadContext,
    state: ReadState,
): ReadLineActions {
    val uriHandler = LocalUriHandler.current
    val left =
        read.effects.unsubscriptions.left
            .collectAsState()
    val lines =
        remember(read, left, state) {
            ReadLineActions(read, left, view = { state.viewed = it }) { openLink(uriHandler::openUri, it) }
        }
    DisposableEffect(lines) { onDispose { lines.transfers.left = true } }
    return lines
}

/**
 * What only the Read view can do with [page], for its bar and ⋯ menu: mute the conversation,
 * show or hide the remote images [look] blocks, block the sender, and leave the page's mailing
 * list through [act]. Each is null where the page cannot take it.
 */
internal fun ReadParts.pageExtras(
    page: MailMessage,
    look: ReadPageLook,
    act: ReadLineActions,
): PageExtras =
    PageExtras(
        mute = muteSwitch(),
        images = look.imagesSwitch(page, state.bodies.body(page)),
        onBlock = blockSender(page),
        onUnsubscribe = unsubscribe(page, look, act),
    )

/**
 * Muting the conversation, once the view knows whether it is muted. The switch flips at once and
 * goes back, with a toast, when the server refuses.
 */
private fun ReadParts.muteSwitch(): ActionSwitch? {
    val edits = read.services.edits
    val muted = state.muted
    if (edits == null || muted == null) return null
    return ActionSwitch(muted) { on ->
        state.muted = on
        read.effects.launch {
            if (!edits.setMuted(row, on)) {
                state.muted = !on
                read.effects.toasts.show(ToastMessage("Couldn't change mute. Try again."))
            }
        }
    }
}

/**
 * Sends mail from [page]'s sender to Spam from now on, then says whether it worked, so "Sender
 * blocked" is never shown for a block not saved; null for the user's own message.
 */
private fun ReadParts.blockSender(page: MailMessage): (() -> Unit)? {
    val blocks = read.services.sender.blocks
    if (blocks == null || page.isOwn(read.replies.own, page.sender)) return null
    val toasts = read.effects.toasts
    return { read.effects.launch { toasts.show(ToastMessage(blocks.block(page).message)) } }
}

/** Leaves [page]'s mailing list. Null once it is left, in Spam, or for mail from no list. */
private fun ReadParts.unsubscribe(
    page: MailMessage,
    look: ReadPageLook,
    act: ReadLineActions,
): (() -> Unit)? {
    val content = content(page)
    val how = content?.unsubscribe?.takeUnless { inJunk(page.location.mailboxIds, look.folders) }
    if (how == null || !act.subscribed(page, how)) return null
    return { act.unsubscribe(page, how) }
}

private val BlockOutcome.message: String
    get() =
        when (this) {
            BlockOutcome.Blocked -> "Sender blocked"
            BlockOutcome.UnusableAddress -> "This sender's address can't be blocked."
            BlockOutcome.EditedElsewhere -> EDITED_ELSEWHERE_NOTICE
            BlockOutcome.Failed -> "Couldn't block. Try again."
        }

private const val EDITED_ELSEWHERE_NOTICE =
    "Not blocked: the rules were edited in another app. Change them on a folder's page first."
