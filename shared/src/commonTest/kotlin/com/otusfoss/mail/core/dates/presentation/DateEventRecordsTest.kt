package com.otusfoss.mail.core.dates.presentation

import com.otusfoss.core.storage.InMemoryStringMapStore
import com.otusfoss.mail.core.dates.domain.DatedMail
import com.otusfoss.mail.core.dates.domain.MailDateStore
import com.otusfoss.mail.core.dates.domain.SavedDate
import com.otusfoss.mail.core.dates.domain.leg
import com.otusfoss.mail.core.dates.domain.movedTo
import com.otusfoss.mail.core.dates.domain.off
import com.otusfoss.mail.core.dates.domain.record
import com.otusfoss.mail.core.remoteimages.domain.MessageKey
import com.otusfoss.mail.core.storage.DeviceStore
import com.otusfoss.mail.feature.inbox.presentation.actions.offerMessage
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

/** What [MailDates] keeps of the events that hold its dates. */
class DateEventRecordsTest {
    private val store = DeviceStore(InMemoryStringMapStore(), MailDateStore)
    private val dates = MailDates(store)
    private val mail = MessageKey("ada", "ticket")

    private fun add(vararg days: Int) =
        dates.add("ada", mapOf("ticket" to record(1, *days.map { leg(it) }.toTypedArray())))

    private fun save(
        day: Int,
        uid: String? = "u$day",
    ) = dates.eventRecorder(mail).invoke(leg(day), uid?.let { SavedDate(it, leg(day)) })

    private fun uid(day: Int) = dates.event(mail, leg(day))?.uid

    private fun days() = dates[mail].map { it.day.day }

    @Test
    fun aSavedEventIsKeptForItsDateAloneAlsoAfterARestart() {
        add(12, 19)

        save(19)

        assertEquals("u19", uid(19))
        assertNull(uid(12))
        assertEquals("u19", MailDates(store).event(mail, leg(19))?.uid)
    }

    @Test
    fun recordingWhatIsKnownAgainChangesNothingAmongSeveralDates() {
        add(12, 19)
        save(12)
        save(19)
        val before = dates.decisions

        save(12)
        save(19)

        assertSame(before, dates.decisions)
        assertEquals(listOf("u12", "u19"), dates.decisions[mail]?.events?.map { it.uid })
    }

    @Test
    fun aDateTheUserMovedKeepsItsEvent() {
        add(12)
        save(12)
        val moved = leg(12).movedTo(LocalDate(2027, 3, 14), leg(12).time, TimeZone.UTC)

        dates.change(mail, leg(12), moved)

        assertEquals("u12", dates.event(mail, moved)?.uid)
    }

    @Test
    fun savingAnEventLeavesTheDatesAsFoundSoALaterMailCanStillTakeOneBack() {
        add(12)
        save(12)

        dates.add("ada", mapOf("cancelled" to record(2, calls = listOf(off(12)))))

        assertEquals(emptyList(), days())
    }

    @Test
    fun anEventThatIsGoneLeavesNothingBehind() {
        add(12)
        save(12)

        save(12, uid = null)

        assertNull(uid(12))
        assertEquals(emptyMap(), store.read())
    }

    @Test
    fun aDecisionWithAnEventLastsUntilItsDay() {
        add(12, 19)
        save(12)

        assertEquals(19, store.read()[mail]?.until?.day)
    }

    @Test
    fun removingADateAndUndoingItKeepTheEvent() {
        add(12)
        save(12)

        val undo = dates.remove(mail)
        assertEquals("u12", uid(12), "Remove date leaves the event alone")
        undo()

        assertEquals(listOf(12), days())
        assertEquals("u12", uid(12))
    }

    @Test
    fun puttingTheTicketAwayAndUndoingItKeepTheEvent() {
        add(12)
        save(12)
        val row = offerMessage("ticket").copy(emailId = "ticket")

        val undo = checkNotNull(dates.putAwayTickets(row, today = LocalDate(2027, 3, 12)))
        assertEquals("u12", uid(12))
        assertEquals(LocalDate(2027, 3, 12), dates.decisions[mail]?.putAway)
        undo()

        assertEquals("u12", uid(12))
        assertNull(dates.decisions[mail]?.putAway)
    }

    @Test
    fun anEventDoesNotLoadTheListAgainAndARemovedDateDoes() {
        add(12)
        val before = dates.rowChoices

        save(12)
        assertEquals(before, dates.rowChoices)

        dates.remove(mail)
        assertNotEquals(before, dates.rowChoices)
    }

    @Test
    fun whatThisDeviceAddedUnderAFilesUidIsKnownFromEveryMailOfTheLogin() {
        val filed = leg(12).copy(uid = "t-1")
        dates.add("ada", mapOf("ticket" to record(1, filed), "reminder" to record(2, filed)))
        val later = DatedMail(MessageKey("ada", "reminder"), filed)
        val record = dates.eventRecorder(mail)

        record(filed, SavedDate("t-1", filed))
        assertFalse(dates.calendarDate(later).written, "Finding an event does not add it")

        record(filed, SavedDate("t-1", filed, written = true))
        record(filed, SavedDate("t-1", filed))

        assertTrue(dates.calendarDate(later).written)
        assertFalse(dates.calendarDate(later.copy(mail = MessageKey("bob", "reminder"))).written)
    }

    @Test
    fun whatTheCardAddsWhileTheSwitchIsOffIsStillTheApps() {
        var on = true
        val dates = MailDates(store) { on }
        val filed = leg(12).copy(uid = "t-1")
        dates.add("ada", mapOf("ticket" to record(1, filed)))

        on = false
        dates.cardStored(mail, stored = true)
        on = true

        assertTrue(dates.calendarDate(DatedMail(mail, filed)).written)
    }

    @Test
    fun aSaveThatAnswersAfterTheAccountWasRemovedKeepsNothing() {
        add(12)
        val record = dates.eventRecorder(mail)

        dates.forget("ada")
        record(leg(12), SavedDate("u12", leg(12)))

        assertEquals(emptyMap(), store.read())
    }
}
