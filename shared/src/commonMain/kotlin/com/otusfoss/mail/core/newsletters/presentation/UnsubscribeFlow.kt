package com.otusfoss.mail.core.newsletters.presentation

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.otusfoss.core.designsystem.shared.controls.elements.UiAction
import com.otusfoss.core.designsystem.shared.feedback.components.ToastMessage
import com.otusfoss.core.designsystem.shared.feedback.components.ToastState
import com.otusfoss.mail.core.messages.domain.MailMessage
import com.otusfoss.mail.core.messages.domain.Unsubscribe
import com.otusfoss.mail.core.newsletters.domain.SubscriptionKey
import com.otusfoss.mail.core.newsletters.domain.UnsubscribeResult
import com.otusfoss.mail.core.newsletters.domain.Unsubscriber
import com.otusfoss.mail.core.newsletters.domain.Unsubscriptions

/**
 * Unsubscribing, as the open mail's More actions and the Subscriptions page both do it. A list
 * that takes a request shows as left at once and gets the request only when the Undo toast closes,
 * since a sent request cannot be taken back. A list that only has a web page opens it. The request
 * runs in [launch], which outlives the page, and [onLeft] follows once the list took it.
 */
class UnsubscribeFlow(
    private val unsubscriber: Unsubscriber,
    private val unsubscriptions: Unsubscriptions,
    private val toasts: ToastState,
    private val onLeft: suspend (MailMessage) -> Unit = {},
    private val launch: (suspend () -> Unit) -> Unit,
) {
    /** The unsubscribe page waiting for the user to open it, if any. */
    var webPage by mutableStateOf<String?>(null)

    /** Leaves [message]'s list by [how], which [unsubscriptions] shows as left from now on. */
    fun unsubscribe(
        message: MailMessage,
        how: Unsubscribe,
        openLink: (String) -> Unit,
    ) {
        val web = how.web
        if (!how.takesRequest && web != null) return openLink(web)
        val key = SubscriptionKey.of(message, how)
        unsubscriptions.requesting(key)
        val undo = UiAction("Undo") { unsubscriptions.cancelled(key) }
        toasts.show(ToastMessage(UNSUBSCRIBED, undo, onClose = { launch { send(message, how, key) } }))
    }

    private suspend fun send(
        message: MailMessage,
        how: Unsubscribe,
        key: SubscriptionKey,
    ) {
        val result = unsubscriber.unsubscribe(message, how)
        if (result == UnsubscribeResult.Done) {
            unsubscriptions.confirmed(key)
            return onLeft(message)
        }
        unsubscriptions.cancelled(key)
        // The list took no request, so the user stays subscribed until they finish on its page,
        // which opens only once they agree.
        if (result is UnsubscribeResult.OpenLink) {
            webPage = result.url
        } else {
            toasts.show(ToastMessage("Couldn't unsubscribe. Try again."))
        }
    }
}

internal const val UNSUBSCRIBED = "Unsubscribed"
