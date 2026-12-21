package com.otusfoss.mail.core.messages.presentation.actions

import com.otusfoss.mail.core.mailbox.MailboxRole
import com.otusfoss.mail.core.messages.domain.MailAction
import com.otusfoss.mail.core.messages.domain.MailMessage

/**
 * What a message waiting in Scheduled can do: open in Write with its time ([edit]), go now
 * ([sendNow]), or stay unsent in Drafts ([cancel]).
 */
class ScheduledActions(
    val edit: (MailMessage) -> Unit,
    val sendNow: (MailMessage) -> Unit,
    val cancel: (MailMessage) -> Unit,
)

/**
 * Edit, Send now, and Cancel send of a message waiting in Scheduled; null elsewhere or without
 * [PageSubject.scheduled]. Edit keeps the message where it is, so Write opens over its page.
 */
internal fun PageSubject.offerScheduled(action: MailAction): OfferedAction? {
    val actions = scheduled?.takeIf { role == MailboxRole.Scheduled } ?: return null
    val run =
        when (action) {
            MailAction.EditScheduled -> actions.edit
            MailAction.SendNow -> actions.sendNow
            MailAction.CancelSend -> actions.cancel
            else -> null
        }
    val effect = OfferEffect.of(leaves = action != MailAction.EditScheduled)
    return run?.let { OfferedAction(action.label, action.symbol, effect) { it(message) } }
}
