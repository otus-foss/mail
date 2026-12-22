package com.otusfoss.mail.core.dates.presentation

import com.otusfoss.mail.core.calendars.domain.CalendarChoice
import com.otusfoss.mail.core.dates.domain.CalendarDate
import com.otusfoss.mail.core.dates.domain.CalendarEntry
import com.otusfoss.mail.core.dates.domain.DateCalendar
import com.otusfoss.mail.core.dates.domain.DateLookup
import com.otusfoss.mail.core.dates.domain.EventMove
import com.otusfoss.mail.core.dates.domain.EventRemoval
import com.otusfoss.mail.core.dates.domain.EventSave
import com.otusfoss.mail.core.dates.domain.EventState
import com.otusfoss.mail.core.dates.domain.MailDate
import kotlinx.coroutines.CompletableDeferred

/**
 * A calendar that answers as a test sets it, and records what it is asked in [calls]. While [held]
 * is set, a lookup or a change waits for it.
 */
internal class FakeDateCalendar : DateCalendar {
    var answer: DateLookup = found(EventState.Missing)
    var works = true
    var moves = EventMove.Moved

    /** Whether somebody else's event holds the date, so that saving writes nothing. */
    var others = false

    /** Whether the event is a meeting or a series, which is not removed. */
    var kept = false
    var held: CompletableDeferred<Unit>? = null
    val calls = mutableListOf<String>()

    /** The date each move went from. */
    val movedFrom = mutableListOf<MailDate>()

    /** The zone each move named as its event's. */
    val movedZones = mutableListOf<String?>()

    override suspend fun find(date: CalendarDate): DateLookup = ask("find") { answer }

    override suspend fun save(
        date: CalendarDate,
        entry: CalendarEntry,
    ): EventSave? = ask("save") { EventSave(UID, written = !others).takeIf { works } }

    override suspend fun move(
        date: CalendarDate,
        from: MailDate,
    ): EventMove =
        ask("move") {
            movedFrom += from
            movedZones += date.zone
            moves
        }

    override suspend fun remove(date: CalendarDate): EventRemoval =
        ask("remove") {
            when {
                kept -> EventRemoval.Kept
                works -> EventRemoval.Removed
                else -> EventRemoval.Failed
            }
        }

    private suspend fun <T> ask(
        name: String,
        answer: () -> T,
    ): T {
        calls += name
        held?.await()
        return answer()
    }

    companion object {
        const val UID = "uid"

        /** Calendars that can be written to, with the date's event as [event]. */
        fun found(
            event: EventState,
            zone: String? = null,
            ours: Boolean = true,
        ): DateLookup {
            val home = CalendarChoice("home", "Home", color = null)
            return DateLookup.Writable(listOf(home), home, UID, event, zone, ours)
        }
    }
}
