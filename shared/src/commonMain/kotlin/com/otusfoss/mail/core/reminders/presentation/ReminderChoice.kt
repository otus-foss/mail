package com.otusfoss.mail.core.reminders.presentation

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.otusfoss.core.dateformat.DateFormatter
import com.otusfoss.core.designsystem.shared.controls.elements.UiAction
import com.otusfoss.core.designsystem.shared.feedback.components.ToastMessage
import com.otusfoss.core.designsystem.shared.feedback.components.ToastState
import com.otusfoss.mail.core.messages.domain.MailMessage
import com.otusfoss.mail.core.messages.domain.instantAhead
import com.otusfoss.mail.core.messages.domain.memberMailboxes
import com.otusfoss.mail.core.messages.presentation.components.ReadyTime
import com.otusfoss.mail.core.reminders.domain.Reminder
import com.otusfoss.mail.core.reminders.domain.ReminderReason
import com.otusfoss.mail.core.reminders.domain.Reminders
import com.otusfoss.mail.core.reminders.domain.drop
import com.otusfoss.mail.core.reminders.domain.isSentIn
import com.otusfoss.mail.core.reminders.domain.isSetOn
import com.otusfoss.mail.core.reminders.presentation.components.remindsLabel
import com.otusfoss.mail.core.remoteimages.domain.MessageKey
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Clock
import kotlin.time.Instant

/** Said when the device could not store a reminder. */
internal const val NO_REMINDER = "Couldn't set the reminder"

/**
 * The Remind me sheet of the whole app, so it outlives the page or bar that opened it, such as a
 * message that closes once a time is chosen. The reminders are saved in [work], and a toast then
 * says when each comes back, with Undo.
 */
internal class ReminderChoice(
    private val reminders: Reminders,
    private val work: CoroutineScope,
    private val toasts: ToastState,
    private val dates: () -> DateFormatter,
    private val now: () -> Instant = { Clock.System.now() },
    // Clears the alerts of mail a reminder puts away.
    private val putAway: suspend (List<MessageKey>) -> Unit = {},
    private val zone: () -> TimeZone = { TimeZone.currentSystemDefault() },
) {
    /** What the sheet asks now; null while it is closed. */
    var request by mutableStateOf<Request?>(null)
        private set

    val all: StateFlow<Map<MessageKey, Reminder>?> get() = reminders.all

    /**
     * Opens the times for [messages]; [onChosen] runs once the user picked one or removed the
     * reminder. [first] is a time of the caller's that leads the ready-made ones. The sheet asks
     * it while it composes, so the time follows what it is worked out from.
     */
    fun choose(
        messages: List<MailMessage>,
        onChosen: () -> Unit,
        first: () -> ReadyTime? = { null },
    ) {
        request =
            Request({ chosen(messages, it) }, first) { at ->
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
        // The draft can have gone to the server since its last save, which gave it a new id.
        var current by mutableStateOf<MessageKey?>(null)
        work.launch { withSaved { current = it } }
        request =
            Request({ all ->
                val mail = current ?: stored()
                all.firstOrNull { it.waits && it.mail == mail }?.at?.toLocalDateTime(zone())
            }) { at ->
                work.launch { remindDraft(withSaved, at) }
            }
    }

    /** The time every one of [messages] waits for; null when they differ or one waits for none. */
    fun chosen(
        messages: List<MailMessage>,
        all: Collection<Reminder>,
    ): LocalDateTime? =
        messages
            .map { message -> all.shownFor(message)?.at }
            .distinct()
            .singleOrNull()
            ?.toLocalDateTime(zone())

    /** Brings [messages] back at [at] in place of any earlier time, or not at all for null. */
    suspend fun remind(
        messages: List<MailMessage>,
        at: LocalDateTime?,
    ) {
        val setMillis = now().toEpochMilliseconds()
        val time = at?.instantAhead(now(), zone())
        val replaced =
            messages.mapNotNull { message ->
                val saved = reminders.load().values
                // Removing takes only the one the sheet showed: the conversation may have another.
                val earlier =
                    if (at == null) listOfNotNull(saved.shownFor(message)) else saved.filter { it.isSetOn(message) }
                val next = time?.let { message.reminder(it.toEpochMilliseconds(), setMillis) }
                if (next != null && !reminders.set(next)) return toasts.show(ToastMessage(NO_REMINDER))
                earlier.filter { it.mail != next?.mail }.forEach { reminders.drop(it.mail) }
                next?.let { set -> set to earlier.filterNot { it.isSentIn(message) } }
            }
        if (at == null) return
        // The last first, since two emails of one conversation replace each other's reminder.
        offerUndo(at, group = replaced.map { (set, _) -> set.mail }) {
            replaced.asReversed().forEach { (set, earlier) -> putBack(set, earlier) }
        }
        // An alert still up for mail that is now put away would lead to a row the Inbox leaves out.
        putAway(messages.flatMap { it.mails })
    }

    /** Swaps [set] for the [earlier] ones, unless it went meanwhile, as with deleted mail, or was set again. */
    private suspend fun putBack(
        set: Reminder,
        earlier: List<Reminder>,
    ) {
        if (reminders.load()[set.mail]?.setMillis != set.setMillis) return
        earlier.forEach { reminders.set(it) }
        if (earlier.none { it.mail == set.mail }) reminders.drop(set.mail)
    }

    /** Brings the draft [withSaved] stores back at [at] in place of any earlier time, or not at all for null. */
    suspend fun remindDraft(
        withSaved: suspend (suspend (MessageKey) -> Unit) -> Unit,
        at: LocalDateTime?,
    ) {
        val atMillis = at?.instantAhead(now(), zone())?.toEpochMilliseconds()
        val setMillis = now().toEpochMilliseconds()
        withSaved { mail ->
            if (atMillis == null) {
                reminders.drop(mail)
            } else {
                val earlier = reminders.load()[mail]
                if (reminders.set(Reminder(mail.loginId, mail.emailId, atMillis, setMillis, draft = true))) {
                    offerUndo(at, DraftToast) { putBackDraft(setMillis, earlier) }
                } else {
                    toasts.show(ToastMessage(NO_REMINDER))
                }
            }
        }
    }

    /** Swaps the draft's reminder set at [setMillis], which followed it to its newest copy, for the [earlier] one. */
    private suspend fun putBackDraft(
        setMillis: Long,
        earlier: Reminder?,
    ) {
        val set = reminders.load().values.firstOrNull { it.draft && it.setMillis == setMillis } ?: return
        reminders.change(set.mail) { earlier?.copy(loginId = it.loginId, emailId = it.emailId) }
    }

    /** Says that mail comes back at [at]. A new time for the same mail, [group], replaces its toast. */
    private fun offerUndo(
        at: LocalDateTime,
        group: Any,
        undo: suspend () -> Unit,
    ) {
        val action = UiAction("Undo") { work.launch { undo() } }
        toasts.show(ToastMessage(dates().remindsLabel(at, nowHere()), action, group))
    }

    fun close() {
        request = null
    }

    fun nowHere(): LocalDateTime = now().toLocalDateTime(zone())

    class Request(
        val chosen: (Collection<Reminder>) -> LocalDateTime?,
        val first: () -> ReadyTime? = { null },
        val onChoose: (LocalDateTime?) -> Unit,
    )

    /** The toast group of the one draft Write has open. */
    private data object DraftToast
}

/**
 * The reminder of [message] that the sheet shows and Remove takes: its own reply check, else the
 * one its conversation waits for.
 */
private fun Collection<Reminder>.shownFor(message: MailMessage): Reminder? =
    filter { it.waits && it.isSetOn(message) && !it.isSentIn(message) }
        .minByOrNull { it.reason == ReminderReason.Asked }

/** Every email of the row's conversation, which its reminder puts away together. */
private val MailMessage.mails: List<MessageKey>
    get() = (memberMailboxes.keys + emailId).map { MessageKey(location.accountId, it) }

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
