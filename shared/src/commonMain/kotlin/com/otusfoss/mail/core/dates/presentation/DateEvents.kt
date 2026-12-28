package com.otusfoss.mail.core.dates.presentation

import androidx.compose.runtime.mutableStateMapOf
import com.otusfoss.core.designsystem.shared.feedback.components.ToastMessage
import com.otusfoss.core.designsystem.shared.feedback.components.ToastState
import com.otusfoss.mail.core.dates.domain.CalendarDate
import com.otusfoss.mail.core.dates.domain.CalendarEntry
import com.otusfoss.mail.core.dates.domain.DateCalendar
import com.otusfoss.mail.core.dates.domain.DateLookup
import com.otusfoss.mail.core.dates.domain.DateSpan
import com.otusfoss.mail.core.dates.domain.DatedMail
import com.otusfoss.mail.core.dates.domain.EventMove
import com.otusfoss.mail.core.dates.domain.EventRemoval
import com.otusfoss.mail.core.dates.domain.EventState
import com.otusfoss.mail.core.dates.domain.MailDate
import com.otusfoss.mail.core.dates.domain.PhoneCalendar
import com.otusfoss.mail.core.dates.domain.SavedDate
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * The [dates] that are in the calendar, for every screen. A change shows at once and is saved behind
 * it in [scope], one at a time, where only the newest of several quick ones is sent. When it is
 * refused it goes back to what is known. Without a [calendar] nothing is offered, and a login
 * without a calendar to write to is offered the [phone]'s calendar app. One per process, on the
 * main thread; it is Compose state.
 */
class DateEvents(
    val dates: MailDates,
    private val calendar: DateCalendar? = null,
    private val scope: CoroutineScope = MainScope(),
    phone: PhoneCalendar? = null,
) {
    /** The phone's calendar app, which takes the dates of a login without a calendar. */
    val phone = PhoneFallback(phone)
    internal val lookups = DateLookups(scope)

    /** Whether a date is saved, while a change of that is under way. */
    private val pending = mutableStateMapOf<DateKey, Boolean>()

    /** How many times each date was added or removed, so that only the newest counts. */
    private val turns = mutableMapOf<DateKey, Int>()
    private val changing = Mutex()

    /** The changes the calendar took, by mail, which an invite card follows. */
    val changes = EventChanges()

    /** Whether [dated] is in the calendar, as far as this device knows. */
    fun isSaved(dated: DatedMail): Boolean =
        pending[dated.key()] ?: (dates.event(dated.mail, dated.date)?.apart == false)

    /**
     * Whether Add to calendar leads anywhere: once a login is known to have no calendar to write to,
     * only while the phone's calendar app can be opened.
     */
    fun canAdd(dated: DatedMail): Boolean =
        when (lookups[dated.key()]) {
            DateLookup.NoCalendars, DateLookup.ReadOnly -> phone.offered
            else -> calendar != null
        }

    /**
     * Looks [dated] up while a view shows it, until cancelled: what the calendar holds then corrects
     * what the device knows. Nothing is asked for a date the mail has no more, as while the switch is off.
     */
    suspend fun watch(dated: DatedMail) {
        phone.ask()
        val calendar = calendar.takeIf { dated.date in dates[dated.mail] } ?: awaitCancellation()
        lookups.open(dated.key()) { isNewest -> ask(calendar, dated, isNewest) }
    }

    /** What the calendar says of [dated], waiting for the lookup under way; for a tap on Add to calendar. */
    suspend fun lookUp(dated: DatedMail): DateLookup {
        val calendar = calendar ?: return DateLookup.NoCalendars
        return lookups.answer(dated.key()) { isNewest -> ask(calendar, dated, isNewest) }
    }

    /** Puts [entry] in the calendar as the event of [dated]. */
    fun save(
        dated: DatedMail,
        entry: CalendarEntry,
        toasts: ToastState,
    ) {
        val record = dates.eventRecorder(dated.mail)
        put(dated, saved = true, toasts, "Couldn't add it. Try again.") { calendar, date ->
            val done = calendar.save(date, entry)
            if (done != null) {
                val zone = (entry.span as? DateSpan.Timed)?.zone?.id
                val saved = SavedDate(done.uid, dated.date, zone, written = done.written, eventId = done.eventId)
                record(dated.date, saved)
                changes.count(dated.mail)
            } else {
                // The calendars may have changed since they were read, as when one became read-only.
                lookups.refresh(dated.key()) { isNewest -> ask(calendar, dated, isNewest) }
            }
            done != null
        }
    }

    /** Takes the event of [dated] out of the calendar, unless it turns out not to be the app's to remove. */
    fun remove(
        dated: DatedMail,
        toasts: ToastState,
    ) {
        val record = dates.eventRecorder(dated.mail)
        put(dated, saved = false, toasts, "Couldn't remove it. Try again.") { calendar, date ->
            val removal = calendar.remove(date)
            if (removal == EventRemoval.Removed) {
                record(dated.date, null)
                changes.count(dated.mail)
            }
            // Nothing was changed: asked again, the answer takes the row away.
            if (removal == EventRemoval.Kept) {
                lookups.refresh(dated.key()) { isNewest -> ask(calendar, dated, isNewest) }
            }
            removal != EventRemoval.Failed
        }
    }

    /**
     * Changes [dated] to [to], as [MailDates.change] does, and moves its event along when it has one
     * that still starts where the date did. A change that could not be saved says so in [toasts].
     */
    fun change(
        dated: DatedMail,
        to: MailDate,
        toasts: ToastState,
    ) {
        if (!dates.change(dated.mail, dated.date, to)) return toasts.show(ToastMessage(DATE_NOT_SAVED))
        val calendar = calendar ?: return
        val moved = dated.copy(date = to)
        val record = dates.eventRecorder(dated.mail)
        scope.launch {
            // What a lookup or a save under way finds out about the event comes first.
            lookups.settle(dated.key())
            changing.withLock {
                val saved = dates.event(moved.mail, to) ?: return@withLock
                // A later change of the date makes this one moot.
                if (to !in dates[moved.mail]) return@withLock
                val outcome = calendar.move(dates.calendarDate(moved), from = saved.date)
                if (outcome == EventMove.Moved) changes.count(moved.mail)
                if (outcome == EventMove.Failed) toasts.show(ToastMessage("Couldn't move it. Try again."))
                when (outcome) {
                    EventMove.Moved -> record(to, saved.copy(date = to, apart = false))

                    EventMove.Gone -> record(to, null)

                    EventMove.Left -> Unit

                    // The event kept its day, so the sheet offers Add to calendar, which moves it.
                    EventMove.Failed -> record(to, saved.copy(apart = true))
                }
            }
        }
    }

    /** Drops what it holds of a removed account. */
    fun forget(loginId: String) {
        lookups.forget(loginId)
        pending.keys.filter { it.mail.loginId == loginId }.forEach { pending.remove(it) }
        changes.forget(loginId)
    }

    private fun put(
        dated: DatedMail,
        saved: Boolean,
        toasts: ToastState,
        failure: String,
        send: suspend (DateCalendar, CalendarDate) -> Boolean,
    ) {
        val calendar = calendar ?: return
        val key = dated.key()
        val turn = (turns[key] ?: 0) + 1
        turns[key] = turn
        pending[key] = saved
        scope.launch {
            changing.withLock {
                if (turns[key] != turn) return@withLock
                // Asked for here, so that it names the event an earlier turn saved.
                val done = send(calendar, dates.calendarDate(dated))
                if (turns[key] != turn) return@withLock
                pending.remove(key)
                if (!done) toasts.show(ToastMessage(failure))
            }
        }
    }

    private suspend fun ask(
        calendar: DateCalendar,
        dated: DatedMail,
        isNewest: () -> Boolean,
    ): DateLookup {
        val key = dated.key()
        val turn = turns[key]
        val underWay = key in pending
        val record = dates.eventRecorder(dated.mail)
        val answer = calendar.find(dates.calendarDate(dated))
        // A change under way as this began, or made meanwhile, knows better: the server may have
        // answered from before it. So does a lookup that began later.
        val isLatest = !underWay && turns[key] == turn && isNewest()
        if (answer is DateLookup.Writable && isLatest) {
            when {
                answer.event == EventState.Missing -> {
                    record(dated.date, null)
                }

                // What the app may not change holds its date wherever it was moved to.
                answer.event == EventState.AtDate || !answer.ours -> {
                    record(dated.date, SavedDate(answer.uid, dated.date, answer.zone))
                }
            }
        }
        return answer
    }
}

/** Whether Remove from calendar leads anywhere: not for an event known not to be the app's to remove. */
fun DateEvents.canRemove(dated: DatedMail): Boolean = (lookups[dated.key()] as? DateLookup.Writable)?.ours != false
