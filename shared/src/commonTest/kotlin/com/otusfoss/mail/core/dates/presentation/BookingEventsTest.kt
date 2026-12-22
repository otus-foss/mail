package com.otusfoss.mail.core.dates.presentation

import com.otusfoss.core.designsystem.shared.feedback.components.ToastState
import com.otusfoss.core.storage.InMemoryStringMapStore
import com.otusfoss.mail.core.calendars.data.calendarAccount
import com.otusfoss.mail.core.dates.data.JmapDateCalendar
import com.otusfoss.mail.core.dates.data.MailDateReader
import com.otusfoss.mail.core.dates.data.dateMail
import com.otusfoss.mail.core.dates.data.show
import com.otusfoss.mail.core.dates.data.ticket
import com.otusfoss.mail.core.dates.domain.CalendarEntry
import com.otusfoss.mail.core.dates.domain.DateRecord
import com.otusfoss.mail.core.dates.domain.DatedMail
import com.otusfoss.mail.core.dates.domain.MailDateStore
import com.otusfoss.mail.core.dates.domain.movedTo
import com.otusfoss.mail.core.dates.domain.span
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
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

private val ZURICH = TimeZone.of("Europe/Zurich")

/**
 * A two-day festival under one booking number: the confirmation names both days, the reminder the
 * first alone. Each day is one event, whichever mail saves, moves, or removes it, and in whichever
 * order the two are read.
 */
class BookingEventsTest {
    @Test
    fun theReminderKnowsTheDayTheConfirmationSaved() =
        festival {
            confirmationArrives()
            save(CONFIRMATION, day = 12)
            save(CONFIRMATION, day = 13)

            reminderArrives()
            open(REMINDER, day = 12)

            assertTrue(isSaved(REMINDER, day = 12))
            assertEquals(listOf(12, 13), eventDays())
        }

    @Test
    fun theConfirmationKnowsTheDayTheReminderSaved() =
        festival {
            reminderArrives()
            save(REMINDER, day = 12)

            confirmationArrives()
            open(CONFIRMATION, day = 12)
            open(CONFIRMATION, day = 13)

            assertTrue(isSaved(CONFIRMATION, day = 12))
            assertFalse(isSaved(CONFIRMATION, day = 13))

            save(CONFIRMATION, day = 13)
            assertEquals(listOf(12, 13), eventDays())
        }

    @Test
    fun savingFromBothMailsMakesOneEvent() =
        festival {
            reminderArrives()
            confirmationArrives()

            save(CONFIRMATION, day = 12)
            save(REMINDER, day = 12)

            assertEquals(listOf(12), eventDays())
        }

    @Test
    fun aChangeInTheReminderMovesTheEventTheConfirmationSaved() =
        festival {
            confirmationArrives()
            save(CONFIRMATION, day = 12)
            reminderArrives()
            open(REMINDER, day = 12)

            move(REMINDER, day = 12, to = 19)

            assertEquals(listOf(19), eventDays())
        }

    @Test
    fun aChangeInTheConfirmationMovesTheEventTheReminderSaved() =
        festival {
            reminderArrives()
            save(REMINDER, day = 12)
            confirmationArrives()
            open(CONFIRMATION, day = 12)

            move(CONFIRMATION, day = 12, to = 19)

            assertEquals(listOf(19), eventDays())
        }

    @Test
    fun aRemovalInTheReminderTakesTheEventTheConfirmationSaved() =
        festival {
            confirmationArrives()
            save(CONFIRMATION, day = 12)
            save(CONFIRMATION, day = 13)
            reminderArrives()
            open(REMINDER, day = 12)

            remove(REMINDER, day = 12)

            assertEquals(listOf(13), eventDays())
        }

    @Test
    fun aRemovalInTheConfirmationTakesTheEventTheReminderSaved() =
        festival {
            reminderArrives()
            save(REMINDER, day = 12)
            confirmationArrives()
            open(CONFIRMATION, day = 12)

            remove(CONFIRMATION, day = 12)

            assertEquals(emptyList(), eventDays())
        }

    @Test
    fun theSecondDaysReminderLeavesTheFirstDaysEventWhereItIs() =
        festival {
            reminderArrives()
            save(REMINDER, day = 12)
            confirmationArrives()
            secondReminderArrives()

            save(SECOND_REMINDER, day = 13)

            assertEquals(listOf(12, 13), eventDays())
        }

    private fun festival(run: suspend Festival.() -> Unit) =
        runTest {
            val festival = Festival(this)
            festival.connect()
            festival.run()
        }

    private class Festival(
        private val scope: TestScope,
    ) {
        private val server = FakeCalendarServer(dispatcher = StandardTestDispatcher(scope.testScheduler))
        private val dates = MailDates(DeviceStore(InMemoryStringMapStore(), MailDateStore))
        private val events = DateEvents(dates, JmapDateCalendar(server.connections) { ZURICH }, scope)
        private val toasts = ToastState()
        private var arrived = 0L

        /** Fetches the session first, which the test's clock does not wait for. */
        suspend fun connect() {
            server.connections.calendarAccount(ADA_LOGIN.id)
        }

        fun confirmationArrives() = arrive(CONFIRMATION, "[${day(12)},${day(13)}]")

        fun reminderArrives() = arrive(REMINDER, day(12))

        fun secondReminderArrives() = arrive(SECOND_REMINDER, day(13))

        suspend fun open(
            mail: String,
            day: Int,
        ) {
            val dated = dated(mail, day)
            val view = scope.launch { events.watch(dated) }
            settle(except = view)
            view.cancel()
        }

        suspend fun save(
            mail: String,
            day: Int,
        ) {
            val dated = dated(mail, day)
            val entry = CalendarEntry("The Paper Lanterns", dated.date.span(ZURICH), "work")
            events.save(dated, entry, toasts)
            settle()
        }

        suspend fun move(
            mail: String,
            day: Int,
            to: Int,
        ) {
            val dated = dated(mail, day)
            events.change(dated, dated.date.movedTo(LocalDate(2027, 3, to), dated.date.time, ZURICH), toasts)
            settle()
        }

        suspend fun remove(
            mail: String,
            day: Int,
        ) {
            events.remove(dated(mail, day), toasts)
            settle()
        }

        fun isSaved(
            mail: String,
            day: Int,
        ) = events.isSaved(dated(mail, day))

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

        private fun arrive(
            id: String,
            data: String,
        ) {
            val read = MailDateReader(zone = { ZURICH }).read(dateMail(html = ticket(data, "The Paper Lanterns")))
            val record = DateRecord(version = 1, arrived = ++arrived, sender = "example.org", found = read)
            dates.add(ADA_LOGIN.id, mapOf(id to record))
        }

        private fun day(day: Int) = show("2027-03-${day}T20:00:00+01:00")

        private fun dated(
            mail: String,
            day: Int,
        ): DatedMail {
            val key = MessageKey(ADA_LOGIN.id, mail)
            val date = dates[key].single { it.day.day == day }
            return DatedMail(key, date)
        }
    }

    private companion object {
        const val CONFIRMATION = "confirmation"
        const val REMINDER = "reminder"
        const val SECOND_REMINDER = "second reminder"
    }
}
