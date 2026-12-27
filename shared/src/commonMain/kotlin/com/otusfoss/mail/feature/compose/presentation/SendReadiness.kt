package com.otusfoss.mail.feature.compose.presentation

import com.otusfoss.mail.core.messages.domain.Draft
import com.otusfoss.mail.core.messages.domain.MailSender

/**
 * Whether Send can run: the draft has an address to send from, someone to go to, as a chip or
 * still typed, no line of people left unfinished, its files uploaded, and a time its account can hold.
 * The Bcc that From filled in is nobody the user wrote to, so it alone does not count.
 */
val ComposeState.canSend: Boolean
    get() =
        draft.from != null &&
            addressed.recipients.isNotEmpty() &&
            recipients.unfinished.isEmpty() &&
            draft.attachments.all { it.uploadedTo(draft.accountId) } &&
            !sendsTooLate

/** Whether [ComposeState.sendAt] is further ahead than the draft's account holds mail; false while that loads. */
internal val ComposeState.sendsTooLate: Boolean
    get() = !origin.canHold(sendAt, delayLimit)

/** The draft with what is typed, without the people From put there. */
private val ComposeState.addressed: Draft
    get() = draft.withTyped(recipients).let { it.copy(bcc = it.bcc - identityBcc?.filled.orEmpty().toSet()) }

/** Who Send names: everyone in the draft, or nobody while it holds only what From filled in. */
internal val ComposeState.sendsTo: List<MailSender>
    get() = draft.recipients.takeUnless { identityBcc?.filled.orEmpty().containsAll(it) }.orEmpty()
