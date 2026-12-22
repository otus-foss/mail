package com.otusfoss.mail.core.reminders.domain

import com.otusfoss.mail.core.remoteimages.domain.MessageKey
import kotlinx.coroutines.flow.StateFlow

/** The reminders this device keeps, one per email. */
interface Reminders {
    /** Every reminder by its mail; null until [load] has read them once. */
    val all: StateFlow<Map<MessageKey, Reminder>?>

    /** Every reminder by its mail. A store that cannot be read counts as empty. */
    suspend fun load(): Map<MessageKey, Reminder>

    /** Keeps [reminder] in place of an earlier one for its email. Setting the same one twice changes nothing. */
    suspend fun set(reminder: Reminder)

    /** Replaces the reminder of [mail] with what [edit] makes of it, or drops it for null. */
    suspend fun change(
        mail: MessageKey,
        edit: (Reminder) -> Reminder?,
    )
}

/** Drops the reminder of [mail], if it has one. */
suspend fun Reminders.drop(mail: MessageKey) = change(mail) { null }
