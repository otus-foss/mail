package com.otusfoss.mail.feature.mailsettings.presentation

import androidx.compose.runtime.mutableStateMapOf
import com.otusfoss.core.designsystem.shared.controls.elements.UiAction
import com.otusfoss.core.designsystem.shared.feedback.components.ToastMessage
import com.otusfoss.core.designsystem.shared.feedback.components.ToastState
import com.otusfoss.mail.core.calendars.domain.CalendarChoice
import com.otusfoss.mail.feature.mailsettings.domain.DefaultCalendar
import com.otusfoss.mail.feature.mailsettings.domain.DefaultCalendars
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Each account's default calendar. A pick shows at once and saves one after the other per account,
 * in [scope], which outlives the page. A save the server does not take shows what it has and offers
 * Retry in [toasts]. [sent] runs for an account after each save, taken or not.
 */
class DefaultCalendarState(
    private val repository: DefaultCalendars,
    private val scope: CoroutineScope,
    private val toasts: ToastState,
    private val sent: (loginId: String) -> Unit,
) {
    private val shown = mutableStateMapOf<String, DefaultCalendar>()

    /** What the server has, by account. */
    private val saved = mutableMapOf<String, DefaultCalendar>()
    private val locks = mutableMapOf<String, Mutex>()

    /** Counts each account's picks and saves, so a read that began before one does not undo it. */
    private val versions = mutableMapOf<String, Int>()

    /** Null until the account was read. */
    operator fun get(loginId: String): DefaultCalendar? = shown[loginId]

    /** Reads each account again, except where a pick has not reached the server. */
    fun refresh(loginIds: List<String>) {
        loginIds.forEach { scope.launch { read(it) } }
    }

    fun pick(
        loginId: String,
        calendar: CalendarChoice,
    ) {
        val current = shown[loginId] ?: return
        if (current.isSet && current.chosen?.id == calendar.id) return
        versions.countUp(loginId)
        shown[loginId] = current.copy(chosen = calendar, isSet = true)
        scope.launch { locks.getOrPut(loginId) { Mutex() }.withLock { push(loginId) } }
    }

    private suspend fun read(loginId: String) {
        val before = versions[loginId]
        val fresh = repository.read(loginId) ?: return
        if (versions[loginId] != before || shown[loginId] != saved[loginId]) return
        saved[loginId] = fresh
        shown[loginId] = fresh
    }

    private suspend fun push(loginId: String) {
        val wanted = shown[loginId]
        val calendar = wanted?.chosen
        // An earlier save of this account may have sent this pick already.
        if (calendar == null || wanted == saved[loginId]) return
        val now = repository.set(loginId, calendar.id)
        versions.countUp(loginId)
        if (now != null) saved[loginId] = now
        sent(loginId)
        // A pick made during the save has its own save, which follows.
        if (shown[loginId] == wanted) {
            shown[loginId] = saved.getValue(loginId)
            report(loginId, calendar, taken = now?.isSet == true && now.chosen?.id == calendar.id)
        }
    }

    private fun report(
        loginId: String,
        calendar: CalendarChoice,
        taken: Boolean,
    ) {
        val group = "default-calendar" to loginId
        if (taken) {
            toasts.dismiss(group)
        } else {
            val retry = UiAction("Retry") { pick(loginId, calendar) }
            toasts.show(ToastMessage("Couldn't save the default calendar", retry, group = group, sticky = true))
        }
    }
}

private fun MutableMap<String, Int>.countUp(loginId: String) {
    this[loginId] = (this[loginId] ?: 0) + 1
}
