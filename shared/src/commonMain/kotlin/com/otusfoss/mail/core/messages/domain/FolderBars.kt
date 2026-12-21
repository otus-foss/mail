package com.otusfoss.mail.core.messages.domain

import com.otusfoss.mail.core.mailbox.MailboxRole
import com.otusfoss.mail.core.messages.domain.MailAction.AllActions
import com.otusfoss.mail.core.messages.domain.MailAction.CancelSend
import com.otusfoss.mail.core.messages.domain.MailAction.DeleteForever
import com.otusfoss.mail.core.messages.domain.MailAction.EditScheduled
import com.otusfoss.mail.core.messages.domain.MailAction.EmptyFolder
import com.otusfoss.mail.core.messages.domain.MailAction.FollowUp
import com.otusfoss.mail.core.messages.domain.MailAction.Forward
import com.otusfoss.mail.core.messages.domain.MailAction.NotSpam
import com.otusfoss.mail.core.messages.domain.MailAction.Restore
import com.otusfoss.mail.core.messages.domain.MailAction.SendNow
import com.otusfoss.mail.core.settings.domain.ActionBehavior

/**
 * [place]'s default bar on a page of [role] folders; null where the place keeps its usual one.
 * Selections in Sent keep theirs, because Follow up and Forward need one message.
 */
fun ActionBarPlace.folderDefault(role: MailboxRole): ActionBarLayout? =
    when (role) {
        MailboxRole.Junk -> cleanupBar(NotSpam)
        MailboxRole.Trash -> cleanupBar(Restore)
        MailboxRole.Sent -> messageBar(listOf(Forward), FollowUp)
        MailboxRole.Scheduled -> messageBar(listOf(SendNow, CancelSend), EditScheduled)
        MailboxRole.Inbox, MailboxRole.Drafts, MailboxRole.Archive -> null
    }

/** A bar only a single message shows; lists and selections keep their usual one. */
private fun ActionBarPlace.messageBar(
    actions: List<MailAction>,
    primary: MailAction,
): ActionBarLayout? = ActionBarLayout(actions, primary).takeIf { this == ActionBarPlace.Message }

/** Spam and Trash: messages leave with [primary] or for good, and the list can be emptied. */
private fun ActionBarPlace.cleanupBar(primary: MailAction): ActionBarLayout? =
    when (this) {
        ActionBarPlace.Inbox -> ActionBarLayout(listOf(AllActions), EmptyFolder)
        ActionBarPlace.Selection -> ActionBarLayout(listOf(AllActions, DeleteForever), primary)
        ActionBarPlace.Message -> ActionBarLayout(listOf(DeleteForever), primary)
        ActionBarPlace.Compose, ActionBarPlace.Everywhere -> null
    }

/**
 * The bar [place] shows on a page of [role] folders. While the place's saved bar is still its
 * default, in Per screen mode, the folder's default replaces it. A bar the user changed, and the
 * Same everywhere bar, look the same in every folder, except for a message in Scheduled, which
 * only its own bar can edit or send.
 */
fun ActionBehavior.barLayout(
    place: ActionBarPlace,
    role: MailboxRole?,
): ActionBarLayout =
    role
        ?.takeIf {
            it == MailboxRole.Scheduled ||
                (barMode == ActionBarMode.Adaptive && savedLayout(place) == place.defaultLayout)
        }?.let(place::folderDefault)
        ?: barLayout(place)
