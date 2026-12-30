package com.otusfoss.mail

import com.otusfoss.mail.core.calendars.domain.CalendarChoice
import com.otusfoss.mail.core.dates.domain.CalendarDate
import com.otusfoss.mail.core.dates.domain.CalendarEntry
import com.otusfoss.mail.core.dates.domain.DateCalendar
import com.otusfoss.mail.core.dates.domain.DateLookup
import com.otusfoss.mail.core.dates.domain.DateSpan
import com.otusfoss.mail.core.dates.domain.EventMove
import com.otusfoss.mail.core.dates.domain.EventRemoval
import com.otusfoss.mail.core.dates.domain.EventSave
import com.otusfoss.mail.core.dates.domain.EventState
import com.otusfoss.mail.core.dates.domain.MailDate
import com.otusfoss.mail.core.dates.domain.PhoneCalendar
import kotlinx.coroutines.CompletableDeferred

/** A calendar that answers as a test sets it. While [held] is set, a lookup waits for it. */
internal class ScreenCalendar : DateCalendar {
    private val personal = CalendarChoice("personal", "Personal", color = "#a9c7ff")

    /** The calendars it offers; the first takes new events. */
    var calendars = listOf(personal, CalendarChoice("work", "Work", color = "#f2a65a"))
    var event = EventState.Missing

    /** Whether the event is still the app's to move or remove. */
    var ours = true
    var failure: DateLookup? = null
    var works = true
    var held: CompletableDeferred<Unit>? = null
    val saved = mutableListOf<CalendarEntry>()
    var removals = 0

    override suspend fun find(date: CalendarDate): DateLookup {
        held?.await()
        return failure ?: DateLookup.Writable(calendars, calendars.first(), "uid", event, ours = ours)
    }

    override suspend fun save(
        date: CalendarDate,
        entry: CalendarEntry,
    ): EventSave? {
        if (!works) return null
        saved += entry
        event = EventState.AtDate
        return EventSave("uid")
    }

    override suspend fun move(
        date: CalendarDate,
        from: MailDate,
    ): EventMove = if (works) EventMove.Moved else EventMove.Failed

    override suspend fun remove(date: CalendarDate): EventRemoval {
        if (!ours) return EventRemoval.Kept
        if (!works) return EventRemoval.Failed
        removals++
        event = EventState.Missing
        return EventRemoval.Removed
    }
}

/** A phone with a calendar app, which opens while [opens] is true. */
internal class ScreenPhone : PhoneCalendar {
    var opens = true
    val asked = mutableListOf<Pair<String, DateSpan>>()

    override fun canOpen(): Boolean = true

    override fun open(
        title: String,
        span: DateSpan,
    ): Boolean {
        asked += title to span
        return opens
    }
}
