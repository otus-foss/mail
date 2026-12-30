package com.otusfoss.mail.feature.compose.presentation

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.otusfoss.mail.core.messages.domain.ComposeRequest
import com.otusfoss.mail.core.messages.domain.ReplyWait
import com.otusfoss.mail.core.messages.domain.after
import com.otusfoss.mail.core.messages.domain.remindAt
import kotlinx.datetime.LocalDateTime

/**
 * Whether a draft comes back when nobody replies, and when. It waits from the time the mail goes
 * out, [scheduledFor] or else now, so another schedule moves the reminder too.
 */
class DraftReminder(
    chosen: ReplyWait?,
    private val scheduledFor: () -> LocalDateTime?,
    private val clock: () -> LocalDateTime,
) {
    private var chosen by mutableStateOf(chosen)

    val now: LocalDateTime get() = clock()

    /** When the mail goes out if it is sent now; a scheduled time that has passed counts as now. */
    val sentAt: LocalDateTime
        get() {
            val current = now
            return scheduledFor()?.coerceAtLeast(current) ?: current
        }

    /** The wait as it applies to [sentAt], or null for no reminder. */
    val wait: ReplyWait? get() = chosen?.after(sentAt)

    /** When the mail comes back, or null for no reminder. */
    val remindAt: LocalDateTime? get() = wait?.remindAt(sentAt)

    fun choose(wait: ReplyWait?) {
        chosen = wait
    }
}

/** Whether there is a draft to come back to: one with something written, which is no edit of a scheduled mail. */
internal val ComposeState.canRemind: Boolean
    get() = (request as? ComposeRequest.Resume)?.held == null && (edited || stored != null)
