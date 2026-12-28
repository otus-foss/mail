package com.otusfoss.mail.core.dates.presentation

import com.otusfoss.core.designsystem.shared.feedback.components.ToastState
import com.otusfoss.core.storage.InMemoryStringMapStore
import com.otusfoss.core.storage.StringMapStore
import com.otusfoss.mail.core.dates.domain.DatedMail
import com.otusfoss.mail.core.dates.domain.MailDateStore
import com.otusfoss.mail.core.dates.domain.leg
import com.otusfoss.mail.core.dates.domain.record
import com.otusfoss.mail.core.remoteimages.domain.MessageKey
import com.otusfoss.mail.core.storage.DeviceStore
import com.otusfoss.mail.feature.inbox.presentation.actions.offerMessage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** A device that is full: a date shows as changed only once a restart would show it so too. */
class UnsavedDatesTest {
    private val memory = InMemoryStringMapStore()
    private var full = false
    private var commits = 0
    private val map =
        object : StringMapStore by memory {
            override fun commit(values: Map<String, String>): Boolean {
                commits++
                return !full && memory.commit(values)
            }
        }
    private val dates = MailDates(DeviceStore(map, MailDateStore))
    private val ticket = MessageKey("ada", "ticket")

    private fun days(mail: MessageKey = ticket) = dates[mail].map { it.day.day }

    @Test
    fun aChangeThatCannotBeSavedDoesNotShow() {
        dates.add("ada", mapOf("ticket" to record(1, leg(12))))
        full = true

        assertFalse(dates.change(ticket, leg(12), leg(25)))
        assertEquals(listOf(12), days())

        full = false
        assertTrue(dates.change(ticket, leg(12), leg(25)))
        assertEquals(listOf(25), days())
    }

    @Test
    fun aChangeFromTheSheetSaysThatItCouldNotBeSaved() {
        dates.add("ada", mapOf("ticket" to record(1, leg(12))))
        val toasts = ToastState()
        full = true

        DateEvents(
            dates,
            scope = CoroutineScope(Dispatchers.Unconfined),
        ).change(DatedMail(ticket, leg(12)), leg(25), toasts)

        assertEquals(listOf(12), days())
        assertEquals(listOf(DATE_NOT_SAVED), toasts.messages.map { it.text })
    }

    @Test
    fun aRemovalThatCannotBeSavedLeavesTheDateAndSaysSo() {
        dates.add("ada", mapOf("ticket" to record(1, leg(12))))
        val toasts = ToastState()
        full = true

        dates.removeWithUndo(ticket, toasts)

        assertEquals(listOf(12), days())
        assertEquals(listOf(DATE_NOT_SAVED), toasts.messages.map { it.text })
    }

    @Test
    fun anUndoThatCannotBeSavedLeavesTheDateOffAndSaysSo() {
        dates.add("ada", mapOf("ticket" to record(1, leg(12))))
        val toasts = ToastState()
        dates.removeWithUndo(ticket, toasts)
        val undo = checkNotNull(toasts.messages.single().action)
        full = true

        undo.onClick()

        assertEquals(emptyList(), days())
        assertEquals(DATE_NOT_SAVED, toasts.messages.last().text)
    }

    @Test
    fun aTicketThatCannotBePutAwayIsReported() {
        dates.add("ada", mapOf("ticket" to record(1, leg(12))))
        val row = offerMessage("ticket").copy(emailId = "ticket")
        val edits = DateEdits(dates) { LocalDate(2027, 3, 12) }
        var reports = 0
        full = true

        edits.putAway(row) { reports++ }

        assertEquals(1, reports)
        full = false
        edits.putAway(row) { reports++ }
        assertEquals(1, reports)
    }

    @Test
    fun theDatesOfAWholeConversationGoAndComeBackInOneStepEach() {
        val mails = (1..20).map { MessageKey("ada", "m$it") }
        dates.add("ada", mails.associate { it.emailId to record(1, leg(12)) })

        val undo = dates.removeAll(mails)
        assertEquals(1, commits)
        assertEquals(emptyList(), mails.flatMap(::days))

        undo()
        assertEquals(2, commits)
        assertEquals(mails.map { 12 }, mails.flatMap(::days))
    }
}
