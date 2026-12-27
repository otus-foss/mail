package com.otusfoss.mail.feature.compose.presentation

/**
 * Whether Send can run: the draft has an address to send from, someone to go to, as a chip or
 * still typed, no line of people left unfinished, its files uploaded, and a time its account can hold.
 */
val ComposeState.canSend: Boolean
    get() =
        draft.from != null &&
            draft.withTyped(recipients).recipients.isNotEmpty() &&
            recipients.unfinished.isEmpty() &&
            draft.attachments.all { it.uploadedTo(draft.accountId) } &&
            !sendsTooLate

/** Whether [ComposeState.sendAt] is further ahead than the draft's account holds mail; false while that loads. */
internal val ComposeState.sendsTooLate: Boolean
    get() = !origin.canHold(sendAt, delayLimit)
