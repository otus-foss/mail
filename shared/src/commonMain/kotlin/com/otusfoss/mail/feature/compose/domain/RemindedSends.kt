package com.otusfoss.mail.feature.compose.domain

import com.otusfoss.mail.core.messages.domain.ScheduledSends
import com.otusfoss.mail.core.messages.domain.SendCancel
import com.otusfoss.mail.core.messages.domain.SentMessage

/** [sends], where canceling a send also drops the one of its [reminders]. */
class RemindedSends(
    private val sends: ScheduledSends,
    private val reminders: SentReminders,
) : ScheduledSends by sends {
    override suspend fun cancel(message: SentMessage): SendCancel {
        val outcome = sends.cancel(message)
        if (outcome == SendCancel.Stopped) reminders.forget(message)
        return outcome
    }
}
