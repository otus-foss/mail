package com.otusfoss.mail.feature.compose.presentation

import com.otusfoss.core.designsystem.shared.controls.elements.UiAction
import com.otusfoss.core.designsystem.shared.feedback.components.ToastMessage
import com.otusfoss.core.designsystem.shared.feedback.components.ToastState
import com.otusfoss.mail.core.messages.domain.ComposeRequest
import com.otusfoss.mail.core.messages.domain.Draft
import com.otusfoss.mail.core.messages.domain.DraftRepository
import com.otusfoss.mail.core.messages.domain.ScheduledSends
import com.otusfoss.mail.core.messages.domain.SendCancel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlinx.datetime.LocalDateTime

/**
 * Send for a draft that may edit a scheduled send. That send waits unchanged until Send cancels
 * it, in [scope], which must outlive the page; discarding such a draft leaves the send as it was.
 */
internal class HeldEdits(
    private val scope: CoroutineScope,
    private val toasts: ToastState,
    private val scheduled: ScheduledSends,
    private val drafts: DraftRepository,
    private val outgoing: OutgoingMail,
) {
    /**
     * Sends [mail] now, or [at] a time, once the scheduled send it edits is stopped. When that send
     * went, or the server no longer knows it, the edit is saved as a new draft. When it still
     * waits, a toast offers the edit again until the user acts, as it is saved nowhere else. Until
     * the server has answered, the device keeps the edit as a draft of its own.
     */
    fun send(
        mail: Outgoing,
        at: LocalDateTime?,
    ) {
        scope.launch {
            val held = mail.reopen.held ?: return@launch go(mail, at)
            // A draft of its own, so nothing touches the scheduled copy while its send still waits.
            val kept = drafts.keep(mail.draft.ready().copy(emailId = null))
            when (scheduled.cancel(held)) {
                SendCancel.Stopped -> {
                    go(releasing(mail.released(), kept), at)
                }

                SendCancel.Final -> {
                    keepAsNewDraft(mail, ALREADY_SENT, kept)
                    scheduled.fileSent(held.accountId)
                    mail.filed()
                }

                SendCancel.Unknown -> {
                    keepAsNewDraft(mail, NOT_CONFIRMED, kept)
                }

                SendCancel.Waiting -> {
                    release(held.accountId, kept)
                    offer(COULD_NOT_CHANGE, mail, mail.reopen, sticky = true)
                }
            }
        }
    }

    private fun go(
        mail: Outgoing,
        at: LocalDateTime?,
    ) {
        if (at == null) outgoing.send(mail) else outgoing.schedule(mail, at)
    }

    /** [mail], whose copy [kept] on the device goes once the outbox has the message. */
    private fun releasing(
        mail: Outgoing,
        kept: String?,
    ): Outgoing {
        val edit = mail.draft
        // The outbox asks for the draft only after it has saved its entry.
        val ready: suspend () -> Draft = {
            val draft = edit.ready()
            release(draft.accountId, kept)
            draft
        }
        val handed = OutgoingDraft(ready, edit.answered, edit.sent, edit.atSend)
        return Outgoing(handed, mail.reopen, mail.scheduledBefore, mail.filed, mail.open)
    }

    private suspend fun release(
        accountId: String,
        kept: String?,
    ) {
        if (kept != null) drafts.discard(accountId, kept)
    }

    /** Saves [mail] as a new draft, apart from the scheduled copy, and offers it to open. */
    private suspend fun keepAsNewDraft(
        mail: Outgoing,
        text: String,
        kept: String?,
    ) {
        val saved = drafts.save(mail.draft.ready().copy(emailId = kept)).getOrNull()
        val request = mail.reopen.copy(draft = mail.reopen.draft.copy(emailId = saved ?: kept), held = null)
        if (saved == null) offer(text, mail, request, sticky = true) else offer("$text. $SAVED_EDIT", mail, request)
    }

    private fun offer(
        text: String,
        mail: Outgoing,
        request: ComposeRequest.Resume,
        sticky: Boolean = false,
    ) {
        val open = UiAction("Open") { scope.launch { mail.open(request) } }
        toasts.show(ToastMessage(text, open, sticky = sticky))
    }
}

/** What a toast says when a scheduled mail could not be loaded or its send not canceled. */
internal const val COULD_NOT_CHANGE = "Couldn't change scheduled mail"

/** What a toast says when the scheduled mail went before its send could be canceled. */
internal const val ALREADY_SENT = "Already sent"

/** What a toast says when the server no longer knows whether the scheduled mail went. */
internal const val NOT_CONFIRMED = "Couldn't confirm the send"

/** What a toast adds once an edit that cannot replace its scheduled mail is saved as a new draft. */
internal const val SAVED_EDIT = "Edit saved as draft"
