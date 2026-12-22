package com.otusfoss.mail.core.dates.presentation.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import com.otusfoss.core.designsystem.shared.feedback.components.ToastMessage
import com.otusfoss.core.designsystem.shared.feedback.components.ToastState
import com.otusfoss.mail.core.dates.domain.CalendarEntry
import com.otusfoss.mail.core.dates.domain.DateLookup
import com.otusfoss.mail.core.dates.domain.DatedMail
import com.otusfoss.mail.core.dates.domain.eventTitle
import com.otusfoss.mail.core.dates.domain.span
import com.otusfoss.mail.core.dates.presentation.DateEvents
import com.otusfoss.mail.core.dates.presentation.stillHas
import com.otusfoss.mail.core.messages.presentation.components.mailZone
import kotlinx.datetime.LocalDate

/**
 * Add to calendar, wherever it is tapped, for [dated] in the mail with [subject]: it waits for what
 * the calendar says, then shows the event sheet. For a login without a calendar it opens the phone's
 * calendar app instead, and it says in [toasts] that it could not when the server is out of reach.
 * [onDone] runs once the date left the event sheet's hands, and [onClose] when that sheet closes or
 * the date is over or gone.
 */
@Composable
fun AddToCalendar(
    dated: DatedMail,
    subject: String,
    events: DateEvents,
    today: LocalDate,
    toasts: ToastState,
    onClose: () -> Unit,
    onDone: () -> Unit = onClose,
) {
    if (!events.dates.stillHas(dated, today)) {
        LaunchedEffect(dated) { onClose() }
        return
    }
    val answer by produceState<DateLookup?>(null, dated) { value = events.lookUp(dated) }
    val found = answer
    val zone = mailZone()
    val title = eventTitle(dated.date.title, subject)
    if (found is DateLookup.Writable) {
        val draft = remember(dated) { CalendarEntry(title, dated.date.span(zone), found.chosen.id) }
        val save = { entry: CalendarEntry ->
            events.save(dated, entry, toasts)
            onDone()
        }
        EventSheet(draft, found.calendars, today, save, onClose)
    } else if (found != null) {
        LaunchedEffect(found) {
            if (found == DateLookup.Unreachable) {
                toasts.show(ToastMessage("Couldn't add it. Try again."))
            } else {
                events.phone.open(title, dated.date.span(zone))
            }
            onDone()
        }
    }
}
