package com.otusfoss.mail.core.reminders.presentation

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.otusfoss.mail.core.messages.domain.MailMessage
import com.otusfoss.mail.core.reminders.domain.Reminder
import com.otusfoss.mail.core.reminders.domain.Reminders
import com.otusfoss.mail.core.reminders.domain.drop
import com.otusfoss.mail.core.reminders.domain.isAbout
import com.otusfoss.mail.core.remoteimages.domain.MessageKey
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Clock
import kotlin.time.Instant

/**
 * The Remind me sheet of the whole app, so it outlives the page or bar that opened it, such as a
 * message that closes once a time is chosen. The reminders are saved in [work].
 */
internal class ReminderChoice(
    private val reminders: Reminders,
    private val work: CoroutineScope,
    private val now: () -> Instant = { Clock.System.now() },
    private val zone: () -> TimeZone = { TimeZone.currentSystemDefault() },
) {
    /** What the sheet asks now; null while it is closed. */
    var request by mutableStateOf<Request?>(null)
        private set

    val all: StateFlow<Map<MessageKey, Reminder>?> get() = reminders.all

    /** Opens the times for [messages]; [onChosen] runs once the user picked one or removed the reminder. */
    fun choose(
        messages: List<MailMessage>,
        onChosen: () -> Unit,
    ) {
        request =
            Request({ chosen(messages, it) }) { at ->
                onChosen()
                work.launch { remind(messages, at) }
            }
    }

    /**
     * Opens the times for the draft being written, which has the [stored] copy now. [withSaved]
     * saves it first and holds later saves back, so the reminder starts at the copy that exists.
     */
    fun choose(
        stored: () -> MessageKey?,
        withSaved: suspend (suspend (MessageKey) -> Unit) -> Unit,
    ) {
        request =
            Request({ all -> all.firstOrNull { it.waits && it.mail == stored() }?.at?.toLocalDateTime(zone()) }) { at ->
                work.launch { remindDraft(withSaved, at) }
            }
    }

    /** The time every one of [messages] waits for; null when they differ or one waits for none. */
    fun chosen(
        messages: List<MailMessage>,
        all: Collection<Reminder>,
    ): LocalDateTime? =
        messages
            .map { message -> all.firstOrNull { it.waits && it.isAbout(message) }?.at }
            .distinct()
            .singleOrNull()
            ?.toLocalDateTime(zone())

    /** Brings [messages] back at [at] in place of any earlier time, or not at all for null. */
    suspend fun remind(
        messages: List<MailMessage>,
        at: LocalDateTime?,
    ) {
        val setMillis = now().toEpochMilliseconds()
        messages.forEach { message ->
            val earlier = reminders.load().values.filter { it.isAbout(message) }
            val next = at?.toInstant(zone())?.let { message.reminder(it.toEpochMilliseconds(), setMillis) }
            next?.let { reminders.set(it) }
            earlier.filter { it.mail != next?.mail }.forEach { reminders.drop(it.mail) }
        }
    }

    /** Brings the draft [withSaved] stores back at [at] in place of any earlier time, or not at all for null. */
    suspend fun remindDraft(
        withSaved: suspend (suspend (MessageKey) -> Unit) -> Unit,
        at: LocalDateTime?,
    ) {
        val atMillis = at?.toInstant(zone())?.toEpochMilliseconds()
        val setMillis = now().toEpochMilliseconds()
        withSaved { mail ->
            if (atMillis == null) {
                reminders.drop(mail)
            } else {
                reminders.set(Reminder(mail.loginId, mail.emailId, atMillis, setMillis, draft = true))
            }
        }
    }

    fun close() {
        request = null
    }

    fun nowHere(): LocalDateTime = now().toLocalDateTime(zone())

    class Request(
        val chosen: (Collection<Reminder>) -> LocalDateTime?,
        val onChoose: (LocalDateTime?) -> Unit,
    )
}

private fun MailMessage.reminder(
    atMillis: Long,
    setMillis: Long,
) = Reminder(
    location.accountId,
    emailId,
    atMillis,
    setMillis,
    conversation?.threadId.orEmpty(),
    attributes.draft,
)
