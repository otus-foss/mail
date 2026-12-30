package com.otusfoss.mail.core.dates.presentation

import com.otusfoss.core.storage.InMemoryStringMapStore
import com.otusfoss.mail.core.dates.domain.MailDateStore
import com.otusfoss.mail.core.dates.domain.leg
import com.otusfoss.mail.core.dates.domain.record
import com.otusfoss.mail.core.remoteimages.domain.MessageKey
import com.otusfoss.mail.core.storage.DeviceStore
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** The ticket stays while its answer, `reply`, is on its way to Trash, which the server may still refuse. */
class MovedMailTest {
    private val store = DeviceStore(InMemoryStringMapStore(), MailDateStore)
    private val ticket = MessageKey("ada", "ticket")

    /** The dates as a start of the app finds them. */
    private fun started() = MailDates(store).apply { add("ada", mapOf("ticket" to record(1, leg(12)))) }

    private fun MailDates.days() = get(ticket).map { it.day.day }

    @Test
    fun aRefusalAfterARestartGivesTheUsersOwnDateBack() {
        started().apply {
            change(ticket, leg(12), leg(25))
            removeAll(listOf(ticket), with = setOf("reply"))
        }
        val later = started()
        assertEquals(emptyList(), later.days())

        later.moveRefused("bob", setOf("reply"))
        later.moveRefused("ada", setOf("other"))
        assertEquals(emptyList(), later.days(), "Another login's mail, and another mail")
        later.moveRefused("ada", setOf("reply"))

        assertEquals(listOf(25), later.days())
        assertNull(store.read().getValue(ticket).takenOff)
    }

    @Test
    fun aMoveTheServerTookLeavesNothingToGiveBack() {
        val dates = started()
        dates.removeAll(listOf(ticket), with = setOf("reply", "second"))

        dates.moveKept("ada", setOf("reply"))
        assertEquals(
            setOf("second"),
            store
                .read()
                .getValue(ticket)
                .takenOff
                ?.with,
        )
        dates.moveKept("ada", setOf("second"))
        dates.moveRefused("ada", setOf("reply", "second"))

        assertEquals(emptyList(), dates.days())
        assertNull(store.read().getValue(ticket).takenOff)
    }

    @Test
    fun whatTheUserChoseSinceStays() {
        val dates = started()
        dates.removeAll(listOf(ticket), with = setOf("reply"))
        dates.change(ticket, leg(12), leg(19))

        dates.moveRefused("ada", setOf("reply"))

        assertEquals(listOf(19), dates.days())
    }

    @Test
    fun aDateTheUserRemovedIsNotGivenBack() {
        val dates = started()
        dates.remove(ticket)
        dates.removeAll(listOf(ticket), with = setOf("reply"))

        dates.moveRefused("ada", setOf("reply"))

        assertEquals(emptyList(), dates.days())
    }
}
