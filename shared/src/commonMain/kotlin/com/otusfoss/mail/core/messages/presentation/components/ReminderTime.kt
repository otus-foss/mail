package com.otusfoss.mail.core.messages.presentation.components

import androidx.compose.runtime.Composable
import com.otusfoss.mail.core.messages.domain.MailMessage
import kotlinx.datetime.LocalDateTime

/**
 * When the conversation of a message comes back, which the app supplies. It follows the reminders
 * while a screen shows it, and is null while the conversation waits for none.
 */
fun interface ReminderTime {
    @Composable
    fun of(message: MailMessage): LocalDateTime?
}
