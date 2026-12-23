package com.otusfoss.mail.core.dates.presentation

import com.otusfoss.mail.core.dates.domain.DateLookup
import com.otusfoss.mail.core.dates.domain.DateSpan
import com.otusfoss.mail.core.dates.domain.EventState
import com.otusfoss.mail.core.dates.domain.PhoneCalendar
import com.otusfoss.mail.core.dates.domain.SavedDate
import com.otusfoss.mail.core.dates.domain.leg
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** What the calendar is asked while a date is open, and what the answer changes. */
@OptIn(ExperimentalCoroutinesApi::class)
class DateEventsLookupTest {
    private val scene = DateEventsScene()

    @Test
    fun theRecordSpeaksWhileTheLookupRunsAndWhenItFails() =
        runTest {
            val events = scene.events(this)
            scene.dates.eventRecorder(scene.mail).invoke(leg(12), SavedDate("kept", leg(12)))
            scene.calendar.answer = DateLookup.Unreachable
            scene.calendar.held = CompletableDeferred()
            val view = scene.open(this, events)
            assertTrue(events.isSaved(scene.ticket))

            scene.calendar.held?.complete(Unit)
            runCurrent()

            assertTrue(events.isSaved(scene.ticket))
            assertTrue(events.canAdd(scene.ticket))
            view.cancel()
        }

    @Test
    fun theLookupCorrectsTheRecord() =
        runTest {
            val events = scene.events(this)

            suspend fun lookedUp(state: EventState): Boolean {
                scene.calendar.answer = FakeDateCalendar.found(state)
                val view = scene.open(this, events)
                view.cancel()
                runCurrent()
                return events.isSaved(scene.ticket)
            }

            assertFalse(lookedUp(EventState.Elsewhere), "Another mail's time, never saved from this one")
            assertTrue(lookedUp(EventState.AtDate))
            assertTrue(lookedUp(EventState.Elsewhere), "The user moved the event this device saw")
            assertFalse(lookedUp(EventState.Missing))
        }

    @Test
    fun aDateIsLookedUpOncePerOpening() =
        runTest {
            val events = scene.events(this)
            val view = scene.open(this, events)
            val sheet = scene.open(this, events)
            assertEquals(listOf("find"), scene.calendar.calls)

            view.cancel()
            sheet.cancel()
            runCurrent()
            scene.open(this, events).cancel()

            assertEquals(listOf("find", "find"), scene.calendar.calls)
        }

    @Test
    fun anOlderLookupAnsweredLastChangesNothing() =
        runTest {
            val events = scene.events(this)
            val slow = CompletableDeferred<Unit>()
            scene.calendar.held = slow
            scene.open(this, events).cancel()
            runCurrent()

            // Meanwhile another device saved the event, and the date is opened again.
            scene.calendar.held = null
            scene.calendar.answer = FakeDateCalendar.found(EventState.AtDate)
            val view = scene.open(this, events)
            scene.calendar.answer = FakeDateCalendar.found(EventState.Missing)
            slow.complete(Unit)
            runCurrent()

            assertTrue(events.isSaved(scene.ticket))
            assertEquals(FakeDateCalendar.found(EventState.AtDate), events.lookUp(scene.ticket))
            view.cancel()
        }

    @Test
    fun nothingIsAskedWhileTheSwitchIsOff() =
        runTest {
            val events = scene.events(this)
            scene.on = false

            scene.open(this, events).cancel()

            assertEquals(emptyList(), scene.calendar.calls)
        }

    @Test
    fun aTapWaitsForTheLookupUnderWayAndAsksAgainAfterAFailedOne() =
        runTest {
            val events = scene.events(this)
            scene.calendar.answer = DateLookup.Unreachable
            scene.calendar.held = CompletableDeferred()
            val view = scene.open(this, events)
            val tap = async { events.lookUp(scene.ticket) }
            runCurrent()
            assertFalse(tap.isCompleted)

            scene.calendar.held?.complete(Unit)
            assertEquals(DateLookup.Unreachable, tap.await())
            assertEquals(listOf("find"), scene.calendar.calls)

            scene.calendar.answer = FakeDateCalendar.found(EventState.Missing)
            assertEquals(scene.calendar.answer, events.lookUp(scene.ticket))
            assertEquals(listOf("find", "find"), scene.calendar.calls)
            view.cancel()
        }

    @Test
    fun aLoginWithNowhereToSaveOffersNothing() =
        runTest {
            val events = scene.events(this)
            listOf(DateLookup.NoCalendars, DateLookup.ReadOnly).forEach { answer ->
                scene.calendar.answer = answer
                scene.open(this, events).cancel()
                runCurrent()
                assertFalse(events.canAdd(scene.ticket), "$answer")
            }
            assertFalse(DateEvents(scene.dates).canAdd(scene.ticket), "An app without a calendar")
        }

    @Test
    fun aLookupThatAnswersAfterASaveDoesNotUndoIt() =
        runTest {
            val events = scene.events(this)
            val gate = CompletableDeferred<Unit>()
            scene.calendar.held = gate
            val view = scene.open(this, events)
            scene.calendar.held = null
            events.save(scene.ticket, scene.entry, scene.toasts)
            runCurrent()

            gate.complete(Unit)
            runCurrent()

            assertTrue(events.isSaved(scene.ticket))
            view.cancel()
        }

    @Test
    fun aLookupBegunDuringASaveDoesNotUndoIt() =
        runTest {
            val events = scene.events(this)
            val (save, find) = CompletableDeferred<Unit>() to CompletableDeferred<Unit>()
            scene.calendar.held = save
            events.save(scene.ticket, scene.entry, scene.toasts)
            runCurrent()
            // Answered from before the event was there, after the save returned.
            scene.calendar.held = find
            val view = scene.open(this, events)
            save.complete(Unit)
            runCurrent()

            find.complete(Unit)
            runCurrent()

            assertTrue(events.isSaved(scene.ticket))
            view.cancel()
        }

    @Test
    fun aLookupBegunDuringARemovalDoesNotBringTheEventBack() =
        runTest {
            val events = scene.events(this)
            scene.dates.eventRecorder(scene.mail).invoke(leg(12), SavedDate("kept", leg(12)))
            val (removal, find) = CompletableDeferred<Unit>() to CompletableDeferred<Unit>()
            scene.calendar.held = removal
            events.remove(scene.ticket, scene.toasts)
            runCurrent()
            scene.calendar.answer = FakeDateCalendar.found(EventState.AtDate)
            scene.calendar.held = find
            val view = scene.open(this, events)
            removal.complete(Unit)
            runCurrent()

            find.complete(Unit)
            runCurrent()

            assertFalse(events.isSaved(scene.ticket))
            view.cancel()
        }

    @Test
    fun aPhoneCalendarInstalledSinceIsOfferedAtTheNextOpening() =
        runTest {
            var installed = false
            val phone =
                object : PhoneCalendar {
                    override fun canOpen() = installed

                    override fun open(
                        title: String,
                        span: DateSpan,
                    ) = true
                }
            val events = DateEvents(scene.dates, scene.calendar, this, phone)
            scene.events(this)
            scene.calendar.answer = DateLookup.NoCalendars
            scene.open(this, events).cancel()
            runCurrent()
            assertFalse(events.canAdd(scene.ticket))

            installed = true
            scene.open(this, events).cancel()
            runCurrent()

            assertTrue(events.canAdd(scene.ticket))
        }
}
