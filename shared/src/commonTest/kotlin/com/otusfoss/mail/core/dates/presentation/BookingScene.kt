package com.otusfoss.mail.core.dates.presentation

import com.otusfoss.core.designsystem.shared.feedback.components.ToastState
import com.otusfoss.core.storage.InMemoryStringMapStore
import com.otusfoss.mail.core.calendars.data.calendarAccount
import com.otusfoss.mail.core.dates.data.JmapDateCalendar
import com.otusfoss.mail.core.dates.data.MailDateReader
import com.otusfoss.mail.core.dates.data.dateMail
import com.otusfoss.mail.core.dates.data.ticket
import com.otusfoss.mail.core.dates.domain.CalendarEntry
import com.otusfoss.mail.core.dates.domain.DateRecord
import com.otusfoss.mail.core.dates.domain.DatedMail
import com.otusfoss.mail.core.dates.domain.FoundDates
import com.otusfoss.mail.core.dates.domain.MailDateStore
import com.otusfoss.mail.core.dates.domain.movedTo
import com.otusfoss.mail.core.dates.domain.span
import com.otusfoss.mail.core.dates.domain.with
import com.otusfoss.mail.core.remoteimages.domain.MessageKey
import com.otusfoss.mail.core.storage.DeviceStore
import com.otusfoss.mail.testing.ADA_LOGIN
import com.otusfoss.mail.testing.FakeCalendarServer
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.job
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.serialization.json.jsonPrimitive

private val ZURICH = TimeZone.of("Europe/Zurich")

/** Runs [run] once the session of the calendar server is there, which holds the events [stored]. */
internal fun bookings(
    vararg stored: String,
    run: suspend BookingScene.() -> Unit,
) = runTest {
    val scene = BookingScene(this, stored)
    scene.connect()
    scene.run()
}

/**
 * Mails about bookings, in arrival order, over a calendar server that keeps their events. A mail's date
 * is named by its day in March 2027, and by its hour where a day has two.
 */
internal class BookingScene(
    private val scope: TestScope,
    stored: Array<out String>,
) {
    private val server = FakeCalendarServer("", *stored, dispatcher = StandardTestDispatcher(scope.testScheduler))
    private val dates = MailDates(DeviceStore(InMemoryStringMapStore(), MailDateStore))
    private val events = DateEvents(dates, JmapDateCalendar(server.connections) { ZURICH }, scope)
    private val toasts = ToastState()
    private var arrived = 0L

    /** Fetches the session first, which the test's clock does not wait for. */
    suspend fun connect() {
        server.connections.calendarAccount(ADA_LOGIN.id)
    }

    suspend fun open(
        mail: String,
        day: Int,
        hour: Int? = null,
    ) {
        val dated = dated(mail, day, hour)
        val view = scope.launch { events.watch(dated) }
        settle(except = view)
        view.cancel()
    }

    suspend fun save(
        mail: String,
        day: Int,
        hour: Int? = null,
    ) {
        val dated = dated(mail, day, hour)
        val entry = CalendarEntry("The Paper Lanterns", dated.date.span(ZURICH), "work")
        events.save(dated, entry, toasts)
        settle()
    }

    suspend fun move(
        mail: String,
        day: Int,
        to: Int,
        hour: Int? = null,
    ) {
        val dated = dated(mail, day, hour)
        events.change(dated, dated.date.movedTo(LocalDate(2027, 3, to), dated.date.time, ZURICH), toasts)
        settle()
    }

    suspend fun remove(
        mail: String,
        day: Int,
        hour: Int? = null,
    ) {
        events.remove(dated(mail, day, hour), toasts)
        settle()
    }

    fun isSaved(
        mail: String,
        day: Int,
        hour: Int? = null,
    ) = events.isSaved(dated(mail, day, hour))

    fun drop(mail: String) = dates.drop(setOf(MessageKey(ADA_LOGIN.id, mail)))

    /** What another app made of the calendar meanwhile. */
    fun calendarHolds(vararg events: String) = server.holds(*events)

    /** The day of each event the calendar holds. */
    fun eventDays() =
        server.events
            .map {
                LocalDate
                    .parse(
                        it
                            .getValue("start")
                            .jsonPrimitive.content
                            .substringBefore('T'),
                    ).day
            }.sorted()

    /** Waits for every save and lookup under way, which the test's clock alone does not. */
    @OptIn(ExperimentalCoroutinesApi::class)
    private suspend fun settle(except: Job? = null) {
        scope.runCurrent()
        scope.coroutineContext.job.children
            .filter { it != except }
            .toList()
            .joinAll()
    }

    /** [file] is what the mail's calendar file gives, once the server read it. */
    fun arrive(
        id: String,
        data: String,
        file: FoundDates = FoundDates(),
        sender: String = "example.org",
    ) {
        val words = MailDateReader(zone = { ZURICH }).read(dateMail(html = ticket(data, "The Paper Lanterns")))
        val read = words.with(file)
        val record = DateRecord(version = 1, arrived = ++arrived, sender = sender, found = read)
        dates.add(ADA_LOGIN.id, mapOf(id to record))
    }

    private fun dated(
        mail: String,
        day: Int,
        hour: Int?,
    ): DatedMail {
        val key = MessageKey(ADA_LOGIN.id, mail)
        val date = dates[key].single { it.day.day == day && (hour == null || it.time?.hour == hour) }
        return DatedMail(key, date)
    }
}
