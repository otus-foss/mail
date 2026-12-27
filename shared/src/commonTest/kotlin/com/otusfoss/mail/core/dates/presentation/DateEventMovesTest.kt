package com.otusfoss.mail.core.dates.presentation

import com.otusfoss.mail.core.dates.domain.DateSpan
import com.otusfoss.mail.core.dates.domain.DatedMail
import com.otusfoss.mail.core.dates.domain.EventMove
import com.otusfoss.mail.core.dates.domain.EventState
import com.otusfoss.mail.core.dates.domain.leg
import com.otusfoss.mail.core.dates.domain.movedTo
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** What changing a date does to the event it is saved as. */
@OptIn(ExperimentalCoroutinesApi::class)
class DateEventMovesTest {
    private val scene = DateEventsScene()

    /** The ticket's date as the date sheet changes it to [day] of March. */
    private fun on(day: Int) = leg(12).movedTo(LocalDate(2027, 3, day), leg(12).time, TimeZone.UTC)

    @Test
    fun changingASavedDateMovesItsEventFromWhereItWasLastKnown() =
        runTest {
            val events = scene.events(this)
            events.save(scene.ticket, scene.entry, scene.toasts)
            runCurrent()
            scene.calendar.moves = EventMove.Failed
            events.change(scene.ticket, on(14), scene.toasts)
            runCurrent()
            assertEquals(listOf("Couldn't move it. Try again."), scene.said())
            assertEquals(listOf(14), scene.dates[scene.mail].map { it.day.day }, "The mail's date stays as chosen")

            scene.calendar.moves = EventMove.Moved
            val changed = DatedMail(scene.mail, scene.dates[scene.mail].single())
            events.change(
                changed,
                changed.date.movedTo(LocalDate(2027, 3, 16), changed.date.time, TimeZone.UTC),
                scene.toasts,
            )
            runCurrent()

            assertEquals(listOf(12, 12), scene.calendar.movedFrom.map { it.day.day })
            assertTrue(events.isSaved(DatedMail(scene.mail, scene.dates[scene.mail].single())))
        }

    @Test
    fun anEventsZoneIsKeptWithItAndNamedWhenItsDateMoves() =
        runTest {
            val events = scene.events(this)
            val span = DateSpan.Timed(LocalDateTime(2027, 3, 12, 20, 0), TimeZone.of("Europe/Zurich"), 60)
            events.save(scene.ticket, scene.entry.copy(span = span), scene.toasts)
            runCurrent()

            events.change(scene.ticket, on(14), scene.toasts)
            runCurrent()

            assertEquals(listOf<String?>("Europe/Zurich"), scene.calendar.movedZones)
        }

    @Test
    fun theZoneOfAnEventSavedElsewhereIsKeptFromTheLookup() =
        runTest {
            val events = scene.events(this)
            scene.calendar.answer = FakeDateCalendar.found(EventState.AtDate, "Europe/Zurich")
            val view = scene.open(this, events)

            events.change(scene.ticket, on(14), scene.toasts)
            runCurrent()

            assertEquals(listOf<String?>("Europe/Zurich"), scene.calendar.movedZones)
            view.cancel()
        }

    @Test
    fun changingADateMovesAnEventThatIsStillBeingSaved() =
        runTest {
            val events = scene.events(this)
            scene.calendar.held = CompletableDeferred()
            events.save(scene.ticket, scene.entry, scene.toasts)
            events.change(scene.ticket, on(14), scene.toasts)
            runCurrent()

            scene.calendar.held?.complete(Unit)
            runCurrent()

            assertEquals(listOf("save", "move"), scene.calendar.calls)
        }

    @Test
    fun anEventThatIsGoneWhenItsDateMovesIsSavedNoMore() =
        runTest {
            val events = scene.events(this)
            events.save(scene.ticket, scene.entry, scene.toasts)
            runCurrent()
            scene.calendar.moves = EventMove.Gone

            events.change(scene.ticket, on(14), scene.toasts)
            runCurrent()

            assertFalse(events.isSaved(DatedMail(scene.mail, scene.dates[scene.mail].single())))
        }

    @Test
    fun changingADateThatIsNotSavedAsksNothing() =
        runTest {
            val events = scene.events(this)

            events.change(scene.ticket, on(14), scene.toasts)
            runCurrent()

            assertEquals(emptyList(), scene.calendar.calls)
        }

    @Test
    fun aRefusedMoveLeavesTheDateToAddAndTheEventWhereItWas() =
        runTest {
            val events = scene.events(this)
            events.save(scene.ticket, scene.entry, scene.toasts)
            runCurrent()

            scene.calendar.moves = EventMove.Failed
            events.change(scene.ticket, on(19), scene.toasts)
            runCurrent()
            assertFalse(events.isSaved(scene.ticket.copy(date = on(19))))

            scene.calendar.moves = EventMove.Moved
            events.change(scene.ticket.copy(date = on(19)), on(25), scene.toasts)
            runCurrent()

            assertEquals(listOf(leg(12), leg(12)), scene.calendar.movedFrom)
            assertTrue(events.isSaved(scene.ticket.copy(date = on(25))))
        }
}
