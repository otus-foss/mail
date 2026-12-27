package com.otusfoss.mail.core.dates.presentation

import com.otusfoss.mail.core.dates.domain.DateFile
import com.otusfoss.mail.core.dates.domain.DateLookup
import com.otusfoss.mail.core.dates.domain.DateSpan
import com.otusfoss.mail.core.dates.domain.DatedMail
import com.otusfoss.mail.core.dates.domain.EventMove
import com.otusfoss.mail.core.dates.domain.EventState
import com.otusfoss.mail.core.dates.domain.FoundDates
import com.otusfoss.mail.core.dates.domain.SavedDate
import com.otusfoss.mail.core.dates.domain.leg
import com.otusfoss.mail.core.dates.domain.movedTo
import com.otusfoss.mail.core.dates.domain.record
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
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Saving, removing, and moving the events of dates. */
@OptIn(ExperimentalCoroutinesApi::class)
class DateEventsTest {
    private val scene = DateEventsScene()

    /** The ticket's date as the date sheet changes it to [day] of March. */
    private fun on(day: Int) = leg(12).movedTo(LocalDate(2027, 3, day), leg(12).time, TimeZone.UTC)

    @Test
    fun whatTheInviteCardSavesOrRemovesIsKnownWithoutALookup() =
        runTest {
            val events = scene.events(this)
            val filed = leg(12).copy(uid = "t-1")
            scene.dates.add("ada", mapOf("ticket" to record(1, filed)))
            val dated = DatedMail(scene.mail, filed)

            scene.dates.cardStored(scene.mail, stored = true)
            assertEquals("t-1", scene.dates.event(scene.mail, filed)?.uid)
            assertTrue(events.isSaved(dated))

            scene.dates.cardStored(scene.mail, stored = false)
            assertFalse(events.isSaved(dated))
        }

    @Test
    fun theCardAddsTheFilesDaySoAChangedDateIsStillToAdd() =
        runTest {
            val events = scene.events(this)
            val filed = leg(12).copy(uid = "t-1")
            val file = DateFile("b1", FoundDates(listOf(filed)))
            scene.dates.add("ada", mapOf("ticket" to record(1, filed).copy(file = file)))
            val changed = filed.movedTo(LocalDate(2027, 3, 14), filed.time, TimeZone.UTC)
            scene.dates.change(scene.mail, filed, changed)

            scene.dates.cardStored(scene.mail, stored = true, zone = "Europe/Zurich")

            val added = SavedDate("t-1", filed, "Europe/Zurich", written = true, apart = true)
            assertEquals(added, scene.dates.event(scene.mail, changed))
            val dated = DatedMail(scene.mail, changed)
            assertFalse(events.isSaved(dated))

            events.save(dated, scene.entry, scene.toasts)
            runCurrent()

            assertTrue(events.isSaved(dated))
        }

    @Test
    fun somebodyElsesEventUnderADateIsInTheCalendarAndNotThisDevices() =
        runTest {
            val events = scene.events(this)
            scene.calendar.others = true

            events.save(scene.ticket, scene.entry, scene.toasts)
            runCurrent()

            assertTrue(events.isSaved(scene.ticket))
            assertEquals(false, scene.dates.event(scene.mail, leg(12))?.written)
        }

    @Test
    fun aChangeThatTheCalendarTookCountsForTheMailsCard() =
        runTest {
            val events = scene.events(this)
            scene.calendar.works = false
            events.save(scene.ticket, scene.entry, scene.toasts)
            runCurrent()
            assertEquals(0, events.changes[scene.mail])

            scene.calendar.works = true
            events.save(scene.ticket, scene.entry, scene.toasts)
            runCurrent()
            events.remove(scene.ticket, scene.toasts)
            runCurrent()

            assertEquals(2, events.changes[scene.mail])
        }

    @Test
    fun aSaveShowsAtOnceAndIsKeptOnceTheServerHasIt() =
        runTest {
            val events = scene.events(this)

            events.save(scene.ticket, scene.entry, scene.toasts)

            assertTrue(events.isSaved(scene.ticket))
            assertNull(scene.kept(), "Nothing is kept before the server has it")
            runCurrent()
            assertEquals(FakeDateCalendar.UID, scene.kept())
            assertTrue(events.isSaved(scene.ticket))
            assertEquals(emptyList(), scene.said())
        }

    @Test
    fun aRefusedChangeGoesBackAndSaysSo() =
        runTest {
            val events = scene.events(this)
            scene.calendar.works = false
            events.save(scene.ticket, scene.entry, scene.toasts)
            runCurrent()
            assertFalse(events.isSaved(scene.ticket))

            scene.calendar.works = true
            events.save(scene.ticket, scene.entry, scene.toasts)
            runCurrent()
            scene.calendar.works = false
            events.remove(scene.ticket, scene.toasts)
            assertFalse(events.isSaved(scene.ticket))
            runCurrent()

            assertTrue(events.isSaved(scene.ticket))
            assertEquals(listOf("Couldn't add it. Try again.", "Couldn't remove it. Try again."), scene.said())
        }

    @Test
    fun anEventThatTurnsOutToBeAMeetingOrASeriesIsKeptWithoutAWord() =
        runTest {
            val events = scene.events(this)
            events.save(scene.ticket, scene.entry, scene.toasts)
            runCurrent()
            assertTrue(events.canRemove(scene.ticket))
            scene.calendar.kept = true
            scene.calendar.answer = FakeDateCalendar.found(EventState.Elsewhere, ours = false)

            events.remove(scene.ticket, scene.toasts)
            runCurrent()

            assertTrue(events.isSaved(scene.ticket))
            assertFalse(events.canRemove(scene.ticket))
            assertEquals(emptyList(), scene.said())
        }

    @Test
    fun aMeetingOrASeriesCountsAsSavedWhereverItIs() =
        runTest {
            val events = scene.events(this)
            scene.calendar.answer = FakeDateCalendar.found(EventState.Elsewhere, ours = false)

            val view = scene.open(this, events)

            assertTrue(events.isSaved(scene.ticket))
            assertFalse(events.canRemove(scene.ticket))
            view.cancel()
        }

    @Test
    fun ofSeveralQuickTapsOnlyTheNewestCounts() =
        runTest {
            val events = scene.events(this)
            scene.calendar.held = CompletableDeferred()
            events.save(scene.ticket, scene.entry, scene.toasts)
            runCurrent()
            events.remove(scene.ticket, scene.toasts)
            events.save(scene.ticket, scene.entry, scene.toasts)
            events.remove(scene.ticket, scene.toasts)
            assertFalse(events.isSaved(scene.ticket))

            scene.calendar.held?.complete(Unit)
            runCurrent()

            assertEquals(listOf("save", "remove"), scene.calendar.calls)
            assertFalse(events.isSaved(scene.ticket))
            assertNull(scene.kept())
        }

    @Test
    fun aSaveThatAnswersAfterTheAccountWasRemovedKeepsNothing() =
        runTest {
            val events = scene.events(this)
            scene.calendar.held = CompletableDeferred()
            events.save(scene.ticket, scene.entry, scene.toasts)
            runCurrent()

            scene.dates.forget("ada")
            events.forget("ada")
            scene.calendar.held?.complete(Unit)
            runCurrent()

            assertFalse(events.isSaved(scene.ticket))
            assertEquals(emptyMap(), scene.store.read())
        }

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

    @Test
    fun aRefusedSaveAsksAgainWhatCanBeWrittenTo() =
        runTest {
            val events = scene.events(this)
            val view = scene.open(this, events)
            scene.calendar.works = false
            scene.calendar.answer = DateLookup.ReadOnly

            events.save(scene.ticket, scene.entry, scene.toasts)
            runCurrent()

            assertFalse(events.canAdd(scene.ticket))
            view.cancel()
        }
}
