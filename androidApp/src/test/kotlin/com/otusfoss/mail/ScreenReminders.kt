package com.otusfoss.mail

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.otusfoss.mail.core.messages.presentation.MessageReminders
import kotlinx.datetime.LocalDateTime

/**
 * Reminders as a screen sees them: the conversation on screen [waits] for a time, and Remind me keeps
 * the mail ids it was [asked] for. While not [offered], the mail can have no reminder.
 */
internal class ScreenReminders(
    private val offered: Boolean = true,
) {
    var waits by mutableStateOf<LocalDateTime?>(null)
    val asked = mutableListOf<String>()

    val actions =
        ReadViewFixtures.actions(
            reminders =
                MessageReminders(
                    can = { offered },
                    choose = { messages, _, _ -> asked += messages.map { it.emailId } },
                    opened = {},
                    waiting = { waits },
                ),
        )
}
