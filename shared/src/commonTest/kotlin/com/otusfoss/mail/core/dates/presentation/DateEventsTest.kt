package com.otusfoss.mail.core.dates.presentation

import com.otusfoss.mail.core.dates.domain.DateFile
import com.otusfoss.mail.core.dates.domain.DateLookup
import com.otusfoss.mail.core.dates.domain.DatedMail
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
import kotlinx.datetime.TimeZone
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Saving and removing the events of dates. */
@OptIn(ExperimentalCoroutinesApi::class)
class DateEventsTest {
    private val scene = DateEventsScene()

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
