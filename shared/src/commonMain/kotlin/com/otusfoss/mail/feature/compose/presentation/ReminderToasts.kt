package com.otusfoss.mail.feature.compose.presentation

import com.otusfoss.core.designsystem.shared.controls.elements.UiAction
import com.otusfoss.core.designsystem.shared.feedback.components.ToastMessage
import com.otusfoss.core.designsystem.shared.feedback.components.ToastState
import com.otusfoss.mail.core.reminders.presentation.NO_REMINDER
import com.otusfoss.mail.feature.compose.domain.OutboxEntry
import com.otusfoss.mail.feature.compose.domain.SentReminders
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlin.time.Instant

/** What toasts say of a message that went, and of one of its [reminders] that could not be set. */
internal class ReminderToasts(
    private val scope: CoroutineScope,
    private val toasts: ToastState,
    private val reminders: SentReminders,
) {
    /** Says that message [id] went, and whether only its reminder is missing, in the toast of its group. */
    suspend fun sent(id: String) {
        if (reminders.set(id)) toasts.show(ToastMessage("Sent", group = id)) else missing(id, SENT_ONLY)
    }

    /** Says that the reminder of message [id], which the server holds until its time, could not be set. */
    suspend fun scheduled(id: String) {
        if (!reminders.set(id)) missing(id, NO_REMINDER)
    }

    /** Offers the reminder of [entry] left from an earlier run; a scheduled mail may not have gone by [now]. */
    fun offer(
        entry: OutboxEntry,
        now: Instant,
    ) {
        val went = entry.sendAt?.let { it <= now } ?: true
        missing(entry.id, if (went) SENT_ONLY else NO_REMINDER)
    }

    /** Offers to set the reminder of message [id] again, and only that, until the user acts. */
    private fun missing(
        id: String,
        text: String,
    ) {
        val retry = UiAction("Retry") { scope.launch { if (!reminders.set(id)) missing(id, text) } }
        toasts.show(ToastMessage(text, retry, id, sticky = true))
    }
}

/** For a message that went. A scheduled one, which has not gone yet, says [NO_REMINDER]. */
private const val SENT_ONLY = "Sent, but couldn't set the reminder"
