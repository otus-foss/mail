package com.otusfoss.mail.feature.compose.presentation

import com.otusfoss.core.designsystem.shared.controls.elements.UiAction
import com.otusfoss.core.designsystem.shared.feedback.components.ToastMessage
import com.otusfoss.core.designsystem.shared.feedback.components.ToastState
import com.otusfoss.mail.core.messages.domain.ScheduledSends
import com.otusfoss.mail.core.messages.domain.SendCancel
import com.otusfoss.mail.core.messages.domain.SentMessage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlinx.datetime.LocalDateTime

/**
 * Send now and Cancel send for a message waiting in Scheduled, in [scope], which must outlive the
 * page. Each first cancels the send [held], which makes its copy a draft again. A send that still
 * waits offers Retry until the user acts, and one that went is filed in Sent.
 */
internal class ScheduledChanges(
    private val scope: CoroutineScope,
    private val toasts: ToastState,
    private val scheduled: ScheduledSends,
    private val outgoing: OutgoingMail,
) {
    /** Sends the copy as [mail] at once. */
    fun sendNow(
        held: SentMessage,
        mail: Outgoing,
    ) {
        change(held, mail, retry = { sendNow(held, mail) }) { outgoing.send(mail) }
    }

    /** Leaves the copy in Drafts. Undo schedules it as [mail] again, [at] the time it had. */
    fun cancel(
        held: SentMessage,
        mail: Outgoing,
        at: LocalDateTime,
    ) {
        change(held, mail, retry = { cancel(held, mail, at) }) {
            mail.filed()
            toasts.show(ToastMessage(SEND_CANCELED, UiAction("Undo") { outgoing.schedule(mail, at) }))
        }
    }

    private fun change(
        held: SentMessage,
        mail: Outgoing,
        retry: () -> Unit,
        stopped: () -> Unit,
    ) {
        scope.launch {
            when (scheduled.cancel(held)) {
                SendCancel.Stopped -> {
                    stopped()
                }

                SendCancel.Final -> {
                    toasts.show(ToastMessage(ALREADY_SENT))
                    scheduled.fileSent(held.accountId)
                    mail.filed()
                }

                SendCancel.Unknown -> {
                    toasts.show(ToastMessage(NOT_CONFIRMED))
                }

                SendCancel.Waiting -> {
                    toasts.show(ToastMessage(COULD_NOT_CHANGE, UiAction("Retry") { retry() }, sticky = true))
                }
            }
        }
    }
}

/** What a toast says once Cancel send stopped a scheduled mail. */
internal const val SEND_CANCELED = "Send canceled"
