package com.otusfoss.mail.core.dates.presentation

import com.otusfoss.core.designsystem.shared.feedback.components.ToastState
import com.otusfoss.core.storage.InMemoryStringMapStore
import com.otusfoss.mail.core.dates.domain.CalendarEntry
import com.otusfoss.mail.core.dates.domain.DateSpan
import com.otusfoss.mail.core.dates.domain.DatedMail
import com.otusfoss.mail.core.dates.domain.MailDateStore
import com.otusfoss.mail.core.dates.domain.leg
import com.otusfoss.mail.core.dates.domain.record
import com.otusfoss.mail.core.remoteimages.domain.MessageKey
import com.otusfoss.mail.core.storage.DeviceStore
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.datetime.LocalDate

/** One mail with a date on the 12th, a calendar that answers as told, and what the user is told. */
@OptIn(ExperimentalCoroutinesApi::class)
internal class DateEventsScene {
    val store = DeviceStore(InMemoryStringMapStore(), MailDateStore)
    var on = true
    val dates = MailDates(store) { on }
    val calendar = FakeDateCalendar()
    val toasts = ToastState()
    val mail = MessageKey("ada", "ticket")
    val ticket = DatedMail(mail, leg(12))
    val entry = CalendarEntry("Nachtfalter, live", DateSpan.Days(LocalDate(2027, 3, 12)), "home")

    fun events(scope: TestScope): DateEvents {
        dates.add("ada", mapOf("ticket" to record(1, leg(12))))
        return DateEvents(dates, calendar, scope)
    }

    /** The view of [ticket] that looks it up until it is cancelled. */
    fun open(
        scope: TestScope,
        events: DateEvents,
    ): Job = scope.launch { events.watch(ticket) }.also { scope.runCurrent() }

    fun said() = toasts.messages.map { it.text }

    fun kept() = dates.event(mail, leg(12))?.uid
}
