package com.otusfoss.mail.feature.read.presentation.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalUriHandler
import com.otusfoss.core.designsystem.shared.feedback.components.ToastMessage
import com.otusfoss.mail.core.messages.domain.BlockOutcome
import com.otusfoss.mail.core.messages.domain.MailMessage
import com.otusfoss.mail.core.messages.domain.inJunk
import com.otusfoss.mail.core.messages.domain.isOwn
import com.otusfoss.mail.core.messages.presentation.actions.ActionSwitch
import com.otusfoss.mail.core.messages.presentation.actions.PageExtras
import com.otusfoss.mail.core.settings.domain.usesRelay
import com.otusfoss.mail.core.text.presentation.openLink
import com.otusfoss.mail.feature.read.presentation.NewsletterStep
import com.otusfoss.mail.feature.read.presentation.ReadContext

/** What the Read view's strips do, with links opening through the platform's handler. */
@Composable
internal fun rememberStripActions(read: ReadContext): ReadStripActions {
    val uriHandler = LocalUriHandler.current
    val left =
        read.effects.unsubscriptions.left
            .collectAsState()
    val strips = remember(read, left) { ReadStripActions(read, left) { openLink(uriHandler::openUri, it) } }
    DisposableEffect(strips) { onDispose { strips.transfers.left = true } }
    return strips
}

/**
 * What only the Read view can do with [page], for its bar and ⋯ menu: mute the conversation,
 * show or hide the remote images [look] blocks, block the sender, and leave the page's mailing
 * list through [strips]. Each is null where the page cannot take it.
 */
internal fun ReadParts.pageExtras(
    page: MailMessage,
    look: ReadPageLook,
    strips: ReadStripActions,
): PageExtras =
    PageExtras(
        mute = muteSwitch(),
        images = imagesSwitch(page, look),
        onBlock = blockSender(page),
        onUnsubscribe = unsubscribe(page, look, strips),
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
 * Showing [page]'s blocked remote images this time, or hiding them again, as its banner does;
 * null while it has none or its sender may show them. Not on the relay route, whose Show warns
 * before it loads them.
 */
private fun ReadParts.imagesSwitch(
    page: MailMessage,
    look: ReadPageLook,
): ActionSwitch? {
    val bodies = state.bodies
    if (read.privacy.route().usesRelay || !look.blocked(page, bodies.body(page))) return null
    return ActionSwitch(bodies.imagesShown(page)) { show ->
        if (show) bodies.showImages(page) else bodies.hideImages(page)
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

/**
 * Leaves [page]'s mailing list, as its newsletter strip does, also on a page of a conversation,
 * which shows no such strip. Null once it is left, in Spam, or for mail from no list.
 */
private fun ReadParts.unsubscribe(
    page: MailMessage,
    look: ReadPageLook,
    strips: ReadStripActions,
): (() -> Unit)? {
    val content = content(page)
    val how = content?.unsubscribe?.takeUnless { inJunk(page.location.mailboxIds, look.folders) }
    if (how == null || strips.step(page, how) != NewsletterStep.Subscribed) return null
    return { strips.unsubscribe(page, how) }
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
