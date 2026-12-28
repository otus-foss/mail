package com.otusfoss.mail.core.reminders.data

import com.otusfoss.core.jmap.login.LoginLifecycle
import com.otusfoss.mail.core.reminders.domain.Reminder
import com.otusfoss.mail.core.reminders.domain.Reminders
import com.otusfoss.mail.core.remoteimages.domain.MessageKey
import com.otusfoss.mail.core.storage.DeviceStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlin.coroutines.CoroutineContext
import kotlin.time.Instant

/**
 * The reminders in [store], which is read once per process, on [io]. Every change goes through
 * here, and [wake] then asks the platform to check the one due next. Without a store they last as
 * long as the process. An account's reminders go with it.
 */
class DeviceReminders(
    private val store: DeviceStore<MessageKey, Reminder>?,
    private val wake: (Instant) -> Unit = {},
    private val io: CoroutineContext = Dispatchers.IO,
) : Reminders,
    LoginLifecycle {
    private val lock = Mutex()
    private val kept = MutableStateFlow<Map<MessageKey, Reminder>?>(null)

    override val all: StateFlow<Map<MessageKey, Reminder>?> = kept.asStateFlow()

    override suspend fun load(): Map<MessageKey, Reminder> = kept.value ?: lock.withLock { held() }

    override suspend fun set(reminder: Reminder) = edit(onlyStored = true) { it + (reminder.mail to reminder) }

    override suspend fun change(
        mail: MessageKey,
        edit: (Reminder) -> Reminder?,
    ) {
        edit { all ->
            val edited = all[mail]?.let(edit)
            // A draft's reminder follows it to the id of its next copy.
            (all - mail) + listOfNotNull(edited).associateBy { it.mail }
        }
    }

    /** Only now, since a removal can still stop before and leave the account with its reminders. */
    override suspend fun removed(loginId: String) {
        edit { all -> all.filterKeys { it.loginId != loginId } }
    }

    /**
     * Saves what [change] makes of the reminders, also for a caller that is cancelled meanwhile. With
     * [onlyStored] it keeps them as they were, and returns false, when the device could not store the
     * change, so nothing reads one that would be gone after a restart. Other changes hold for this
     * process even then, as a mail that came back must not alert again.
     */
    private suspend fun edit(
        onlyStored: Boolean = false,
        change: (Map<MessageKey, Reminder>) -> Map<MessageKey, Reminder>,
    ): Boolean =
        withContext(NonCancellable) {
            lock.withLock {
                val before = held()
                val after = change(before)
                if (after == before) return@withLock true
                val saved =
                    store == null ||
                        withContext(io) {
                            if (onlyStored) return@withContext store.commit(after)
                            store.write(after)
                            true
                        }
                if (!saved) return@withLock false
                kept.value = after
                after.values
                    .filter { it.waits }
                    .minOfOrNull { it.at }
                    ?.let(wake)
                true
            }
        }

    private suspend fun held(): Map<MessageKey, Reminder> =
        kept.value ?: (store?.let { withContext(io) { it.read() } }.orEmpty()).also { kept.value = it }
}
