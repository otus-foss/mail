package com.otusfoss.mail.core.dates.presentation

import com.otusfoss.mail.core.dates.domain.leg
import com.otusfoss.mail.core.dates.domain.record
import com.otusfoss.mail.core.messages.domain.MailScope
import com.otusfoss.mail.core.messages.domain.RowPlacement
import com.otusfoss.mail.core.messages.presentation.MailEdit
import com.otusfoss.mail.core.remoteimages.domain.MessageKey
import com.otusfoss.mail.feature.inbox.presentation.actions.offerMessage
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** Which edits put a ticket away, and what brings it back. */
class DateEditsTest {
    private val day = LocalDate(2027, 3, 10)
    private val mail = MessageKey("ada", "mticket")
    private val dates = MailDates().apply { add("ada", mapOf("mticket" to record(1, leg(10), leg(14)))) }
    private val edits = DateEdits(dates) { day }

    private val top =
        offerMessage("ticket")
            .copy(placedBy = RowPlacement(LocalDateTime(2027, 3, 10, 8, 0), upcoming = true, dated = true))

    private fun away() = dates.decisions[mail]?.awayUntil

    private fun leave(discards: Boolean = false) = MailEdit(top, setOf("mticket"), MailScope.Inbox, discards = discards)

    private fun save() = MailEdit(top, setOf("mticket"), row = { it })

    @Test
    fun filingPutsTodaysTicketAwayAndLeavesTheReturnLeg() {
        edits.shown(leave())

        assertEquals(day, away(), "The leg on the 14th comes up on the 13th")
    }

    @Test
    fun aRefusedMoveAndAnUndoBringItBack() {
        val refused = leave()
        edits.shown(refused)
        edits.settled(refused, kept = false)
        assertNull(away())

        val kept = leave()
        edits.shown(kept)
        edits.settled(kept, kept = true)
        assertEquals(day, away())
        edits.reverted(leave())
        assertNull(away())
    }

    @Test
    fun deletingAndMarkingChangeNothing() {
        edits.shown(leave(discards = true))
        edits.shown(save())
        assertNull(away())

        edits.shown(leave())
        val refusedFlag = save()
        edits.shown(refusedFlag)
        edits.settled(refusedFlag, kept = false)
        assertEquals(day, away(), "A refused flag says nothing about the filing")
    }

    @Test
    fun aRowThatIsNotOnTopIsFiledAsUsual() {
        edits.shown(MailEdit(offerMessage("ticket"), setOf("mticket"), MailScope.Inbox))

        assertNull(away())
    }

    @Test
    fun aSaveThatFilesTheMailWhereItIsCountsToo() {
        val saved = save()
        edits.readLater(saves = true) { edits.shown(saved) }
        assertEquals(day, away())

        edits.settled(saved, kept = false)

        assertNull(away())
        edits.shown(save())
        assertNull(away(), "Only the save that files it")
    }

    @Test
    fun aDateTheUserChangesComesUpAgainAndRemovingItCanBeUndone() {
        edits.shown(leave())

        val undo = dates.remove(mail)
        assertEquals(emptyList(), dates[mail])
        undo()
        assertEquals(day, away())

        dates.change(mail, dates[mail].first(), leg(11))
        assertNull(away())
    }

    @Test
    fun anUndoneRemovalDoesNotPutAwayWhatAnUndoBroughtBackMeanwhile() {
        val bringBack = edits.putAway(top)
        val putBack = dates.remove(mail)

        bringBack()
        putBack()

        assertNull(away())
        assertEquals(2, dates[mail].size)
    }

    @Test
    fun anUndoFromBeforeAnAccountLeftDoesNothing() {
        val undo = edits.putAway(top)

        dates.forget("ada")
        undo()

        assertEquals(emptyMap(), dates.decisions)
    }
}
