package com.otusfoss.mail.core.dates.presentation

import com.otusfoss.core.storage.InMemoryStringMapStore
import com.otusfoss.mail.core.dates.domain.MailDateStore
import com.otusfoss.mail.core.dates.domain.leg
import com.otusfoss.mail.core.dates.domain.record
import com.otusfoss.mail.core.messages.domain.MailScope
import com.otusfoss.mail.core.messages.domain.RowPlacement
import com.otusfoss.mail.core.messages.presentation.MailEdit
import com.otusfoss.mail.core.remoteimages.domain.MessageKey
import com.otusfoss.mail.core.storage.DeviceStore
import com.otusfoss.mail.feature.inbox.presentation.actions.offerMessage
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** How long a ticket that Read later put away stays away. */
class ReadLaterDatesTest {
    private val day = LocalDate(2027, 3, 10)
    private val store = DeviceStore(InMemoryStringMapStore(), MailDateStore)
    private var dates = start()
    private var edits = DateEdits(dates) { day }

    private val row = offerMessage("ticket")
    private val top =
        row.copy(placedBy = RowPlacement(LocalDateTime(2027, 3, 10, 8, 0), upcoming = true, dated = true))

    private fun start() = MailDates(store) { true }.apply { add("ada", mapOf("mticket" to record(1, leg(10)))) }

    private fun restart() {
        dates = start()
        edits = DateEdits(dates) { day }
    }

    private fun away() = dates.decisions[MessageKey("ada", "mticket")]?.awayUntil

    /** A save from the top of the Inbox, or a removal from the Read later page. */
    private fun readLater(saves: Boolean): MailEdit {
        val edit = MailEdit(if (saves) top else row, setOf("mticket"), row = { it })
        edits.readLater(saves) { edits.shown(edit) }
        return edit
    }

    private fun answer(
        edit: MailEdit,
        kept: Boolean = true,
    ) = edits.settled(edit, kept)

    @Test
    fun takingItOutBringsItBackAlsoAfterARestart() {
        answer(readLater(saves = true))
        restart()
        assertEquals(day, away())

        answer(readLater(saves = false))

        assertNull(away())
    }

    @Test
    fun aRemovalEndsOnlyWhatReadLaterPutAway() {
        val bringBack = edits.putAway(top)
        answer(readLater(saves = true))
        answer(readLater(saves = false))
        assertEquals(day, away(), "Archive had put it away before")

        bringBack()

        assertNull(away())
    }

    @Test
    fun savedTakenOutAndSavedAgainStaysAway() {
        val taps = listOf(readLater(saves = true), readLater(saves = false), readLater(saves = true))

        taps.forEach { answer(it) }

        assertEquals(day, away())
    }

    @Test
    fun aSecondSaveThatIsRefusedLeavesTheRemovalInForce() {
        val (saved, out, again) =
            listOf(readLater(saves = true), readLater(saves = false), readLater(saves = true))

        answer(saved)
        answer(out)
        answer(again, kept = false)

        assertNull(away())
    }

    @Test
    fun aRefusedRemovalLeavesItAway() {
        answer(readLater(saves = true))

        answer(readLater(saves = false), kept = false)

        assertEquals(day, away())
    }

    @Test
    fun filingItAfterTheRemovalKeepsItAwayUntilThatIsUndone() {
        answer(readLater(saves = true))
        val out = readLater(saves = false)
        val archive = MailEdit(top, setOf("mticket"), MailScope.Inbox)
        edits.shown(archive)
        answer(out)
        answer(archive)
        assertEquals(day, away())

        edits.reverted(MailEdit(top, setOf("mticket"), MailScope.Inbox))

        assertNull(away())
    }
}
