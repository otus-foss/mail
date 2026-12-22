package com.otusfoss.mail.core.dates.presentation

import com.otusfoss.core.designsystem.shared.feedback.components.ToastState
import com.otusfoss.core.storage.InMemoryStringMapStore
import com.otusfoss.core.storage.StringMapStore
import com.otusfoss.mail.core.dates.domain.DATE_FINDER_VERSION
import com.otusfoss.mail.core.dates.domain.DateDecision
import com.otusfoss.mail.core.dates.domain.DateKind
import com.otusfoss.mail.core.dates.domain.FoundDates
import com.otusfoss.mail.core.dates.domain.MailDateStore
import com.otusfoss.mail.core.dates.domain.leg
import com.otusfoss.mail.core.dates.domain.movedTo
import com.otusfoss.mail.core.dates.domain.off
import com.otusfoss.mail.core.dates.domain.record
import com.otusfoss.mail.core.remoteimages.domain.MessageKey
import com.otusfoss.mail.core.storage.DeviceStore
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.time.Duration.Companion.minutes

class MailDatesTest {
    private val memory = InMemoryStringMapStore()
    private val store = DeviceStore(memory, MailDateStore)
    private var on = true
    private val dates = MailDates(store) { on }
    private val ticket = MessageKey("ada", "ticket")
    private val code = MessageKey("ada", "code")

    private fun addTicket(vararg days: Int = intArrayOf(12)) =
        dates.add("ada", mapOf("ticket" to record(1, *days.map { leg(it) }.toTypedArray())))

    private fun days(mail: MessageKey = ticket) = dates[mail].map { it.day.day }

    private fun until(mail: MessageKey = ticket) = store.read()[mail]?.until?.day

    @Test
    fun itAnswersWithWhatWasRead() {
        addTicket()
        dates.add("ada", mapOf("code" to record(1).copy(found = FoundDates(codeLifetime = 10.minutes))))

        assertEquals(listOf(12), days())
        assertEquals(10.minutes, dates.codeLifetime(code))
        assertNull(dates.codeLifetime(ticket))
        assertEquals(emptyList(), dates[MessageKey("bob", "ticket")])
    }

    @Test
    fun aMailReadAgainReplacesWhatItHadAlsoWithNothing() {
        addTicket()
        addTicket(13)
        assertEquals(listOf(13), days())

        addTicket(*intArrayOf())

        assertEquals(emptyList(), days())
    }

    @Test
    fun recordsMadeReadyBeforehandStillClearWhatAMailHad() {
        addTicket()

        val read = ReadRecords("ada", mapOf("ticket" to record(1), "code" to record(1, leg(13))))

        assertEquals(setOf(ticket), read.empty)
        assertEquals(setOf(code), read.found.keys)
        dates.add(dates.prepare(read))
        assertEquals(emptyList(), days())
        assertEquals(listOf(13), days(code))
    }

    @Test
    fun aMailReadLaterTakesBackWhatItCancels() {
        addTicket()

        dates.add("ada", mapOf("cancelled" to record(2, calls = listOf(off(12)))))

        assertEquals(emptyList(), days())
    }

    @Test
    fun whileTheSwitchIsOffItAnswersNothingAndKeepsWhatItHas() {
        addTicket()
        dates.add("ada", mapOf("code" to record(1).copy(found = FoundDates(codeLifetime = 10.minutes))))
        on = false

        assertEquals(emptyList(), days())
        assertNull(dates.codeLifetime(code))
        on = true
        assertEquals(listOf(12), days())
        assertEquals(10.minutes, dates.codeLifetime(code))
    }

    @Test
    fun aChangedDateStaysWhateverIsReadLater() {
        addTicket(12, 19)

        dates.change(ticket, leg(12), leg(25))

        assertEquals(listOf(19, 25), days())
        addTicket(13)
        dates.add("ada", mapOf("cancelled" to record(2, calls = listOf(off()))))
        assertEquals(listOf(19, 25), days())
        assertEquals(listOf(19, 25), MailDates(store)[ticket].map { it.day.day }, "A new start reads it back")
    }

    @Test
    fun changingADateThatWasReadAgainMeanwhileReplacesItsNewReading() {
        dates.add("ada", mapOf("ticket" to record(1, leg(12), leg(15, booking = "K2"))))
        val shown = dates[ticket].first()
        dates.add("ada", mapOf("ticket" to record(1, leg(13), leg(15, booking = "K2"))))

        dates.change(ticket, shown, leg(20))

        assertEquals(listOf(15, 20), days())
    }

    @Test
    fun aCorrectionOutlivesARestartAndARereadByANewerFinder() {
        addTicket()
        val moved = leg(12).movedTo(LocalDate(2027, 3, 14), leg(12).time, TimeZone.UTC)
        dates.change(ticket, leg(12), moved)

        val later = MailDates(store)
        later.add("ada", mapOf("ticket" to record(1, leg(12)).copy(version = DATE_FINDER_VERSION + 1)))

        assertEquals(listOf(moved), later[ticket])
    }

    @Test
    fun aRemovalOutlivesARestartAndARereadByANewerFinder() {
        addTicket()
        dates.remove(ticket)

        val later = MailDates(store)
        later.add("ada", mapOf("ticket" to record(1, leg(12)).copy(version = DATE_FINDER_VERSION + 1)))

        assertEquals(emptyList(), later[ticket])
    }

    @Test
    fun aDecisionLastsUntilTheLastDayAnyOfItsDatesNamed() {
        addTicket(20)

        dates.change(ticket, leg(20), leg(2))
        assertEquals(20, until(), "The finder still names the 20th")
        dates.change(ticket, leg(2), leg(25))
        dates.change(ticket, leg(25), leg(3))
        assertEquals(25, until())
    }

    @Test
    fun removingTakesEveryDateAndUndoPutsThemBack() {
        addTicket(12, 19)

        val undo = dates.remove(ticket)

        assertEquals(emptyList(), days())
        assertEquals(19, until())
        addTicket(13)
        assertEquals(emptyList(), days(), "A reread brings nothing back")
        undo()
        assertEquals(listOf(13), days(), "Without a decision before, the finder's dates count again")
        assertEquals(emptyMap(), store.read())
    }

    @Test
    fun undoOfARemovalRestoresTheDateTheUserHadChanged() {
        addTicket()
        dates.change(ticket, leg(12), leg(25))
        val changed = store.read()

        val undo = dates.remove(ticket)
        undo()

        assertEquals(listOf(25), days())
        assertEquals(changed, store.read())
    }

    @Test
    fun undoAfterASecondChangeOfTheSameMailPutsBackWhatWasThereBeforeTheRemoval() {
        addTicket()
        val undo = dates.remove(ticket)

        dates.change(ticket, leg(12), leg(25))
        undo()

        assertEquals(listOf(12), days())
        assertEquals(emptyMap(), store.read())
    }

    @Test
    fun changingBackShowsTheOldDateAndIsStillTheUsersDecision() {
        addTicket()

        dates.change(ticket, leg(12), leg(25))
        dates.change(ticket, leg(25), leg(12))
        dates.add("ada", mapOf("cancelled" to record(2, calls = listOf(off()))))

        assertEquals(listOf(12), days())
    }

    @Test
    fun undoLeavesWhatWasDecidedForAnotherMailAfterIt() {
        addTicket()
        dates.add("ada", mapOf("other" to record(1, leg(14, booking = "K2"))))
        val other = MessageKey("ada", "other")
        val undo = dates.remove(ticket)

        dates.change(other, leg(14, booking = "K2"), leg(15, booking = "K2"))
        undo()

        assertEquals(listOf(12), days())
        assertEquals(listOf(15), days(other))
    }

    @Test
    fun aMailWithoutADateHasNothingToRemove() {
        val undo = dates.remove(ticket)
        undo()

        assertEquals(emptyMap(), store.read())
    }

    @Test
    fun removingASecondTimeDoesNothingAndTheFirstUndoStillWorks() {
        addTicket()
        val undo = dates.remove(ticket)

        dates.remove(ticket)()
        assertEquals(emptyList(), days(), "The second removal has nothing to put back")
        undo()

        assertEquals(listOf(12), days())
    }

    @Test
    fun aSecondRemovalFromTheSheetShowsNoToast() {
        addTicket()
        val toasts = ToastState()
        dates.removeWithUndo(ticket, toasts)

        dates.removeWithUndo(ticket, toasts)

        assertEquals(listOf("Date removed"), toasts.messages.map { it.text })
    }

    @Test
    fun nothingShowsBeforeItIsWritten() {
        val failing =
            DeviceStore(
                object : StringMapStore by memory {
                    override fun write(values: Map<String, String>) = error("No room")
                },
                MailDateStore,
            )
        val dates = MailDates(failing)
        dates.add("ada", mapOf("ticket" to record(1, leg(12))))

        assertFailsWith<IllegalStateException> { dates.remove(ticket) }

        assertEquals(1, dates[ticket].size)
    }

    @Test
    fun aForgottenAccountLeavesNothingAndItsUndoDoesNothing() {
        addTicket()
        dates.add("bob", mapOf("ticket" to record(1, leg(12))))
        val bob = MessageKey("bob", "ticket")
        dates.remove(bob)
        val undo = dates.remove(ticket)

        dates.forget("ada")
        undo()

        assertEquals(emptyList(), days())
        val removed = DateDecision(emptyList(), LocalDate(2032, 3, 12), removed = setOf(DateKind.Event))
        assertEquals(mapOf(bob to removed), store.read())
        assertEquals(setOf("bob"), dates.logins)
    }
}
