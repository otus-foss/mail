package com.otusfoss.mail.core.reminders.domain

import com.otusfoss.mail.core.messages.domain.DraftFollower
import com.otusfoss.mail.core.remoteimages.domain.MessageKey
import kotlinx.coroutines.flow.StateFlow

/** The reminders this device keeps, one per email. */
interface Reminders : DraftFollower {
    /** Every reminder by its mail; null until [load] has read them once. */
    val all: StateFlow<Map<MessageKey, Reminder>?>

    /** Every reminder by its mail. A store that cannot be read counts as empty. */
    suspend fun load(): Map<MessageKey, Reminder>

    /**
     * Keeps [reminder] in place of an earlier one for its email. Setting the same one twice changes
     * nothing. False when the device could not store it, and then the earlier one stays.
     */
    suspend fun set(reminder: Reminder): Boolean

    /** Replaces the reminder of [mail] with what [edit] makes of it, or drops it for null. */
    suspend fun change(
        mail: MessageKey,
        edit: (Reminder) -> Reminder?,
    )

    /** A draft's reminder goes on with its next copy, and ends with the draft. */
    override suspend fun moved(
        from: MessageKey,
        to: MessageKey?,
    ) = change(from) { kept -> to?.let { kept.copy(loginId = it.loginId, emailId = it.emailId) } }
}

/** Drops the reminder of [mail], if it has one. */
suspend fun Reminders.drop(mail: MessageKey) = change(mail) { null }

/** Drops [read], unless its mail's reminder was set again since it was read. */
suspend fun Reminders.drop(read: Reminder) = change(read.mail) { kept -> kept.takeUnless { it == read } }
