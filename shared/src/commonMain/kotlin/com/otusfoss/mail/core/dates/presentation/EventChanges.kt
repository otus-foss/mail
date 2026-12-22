package com.otusfoss.mail.core.dates.presentation

import androidx.compose.runtime.mutableStateMapOf
import com.otusfoss.mail.core.remoteimages.domain.MessageKey

/**
 * How often the date sheet or a strip changed each mail's events in the calendar. It is Compose
 * state, so the invite card of a mail can look again after such a change.
 */
class EventChanges {
    private val counts = mutableStateMapOf<MessageKey, Int>()

    operator fun get(mail: MessageKey): Int = counts[mail] ?: 0

    internal fun count(mail: MessageKey) {
        counts[mail] = get(mail) + 1
    }

    internal fun forget(loginId: String) {
        counts.keys.filter { it.loginId == loginId }.forEach { counts.remove(it) }
    }
}
