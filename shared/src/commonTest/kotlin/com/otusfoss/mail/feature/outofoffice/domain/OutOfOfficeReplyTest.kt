package com.otusfoss.mail.feature.outofoffice.domain

import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class OutOfOfficeReplyTest {
    private val first = LocalDate(2026, 10, 30)
    private val last = LocalDate(2026, 11, 13)
    private val reply = OutOfOfficeReply(enabled = true, firstDay = first, lastDay = last, message = "I'm away")

    @Test
    fun repliesGoOutFromTheFirstDayThroughTheLast() {
        val before = LocalDate(2026, 10, 29)
        assertTrue(reply.isOn(before))
        assertFalse(reply.isSending(before))
        assertTrue(reply.isSending(first))
        assertTrue(reply.isSending(last))
        assertFalse(reply.copy(enabled = false).isSending(first))
    }

    @Test
    fun afterItsLastDayItIsOff() {
        val after = LocalDate(2026, 11, 14)
        assertFalse(reply.isOn(after))
        assertFalse(reply.isSending(after))
    }

    @Test
    fun turningItOnAgainDropsOnlyDatesThatHavePassed() {
        val open = reply.copy(firstDay = null, lastDay = null)
        assertEquals(open, reply.turned(on = true, today = LocalDate(2026, 11, 14)))
        assertEquals(reply, reply.copy(enabled = false).turned(on = true, today = last))
        assertEquals(reply.copy(enabled = false), reply.turned(on = false, today = LocalDate(2026, 11, 14)))
    }
}
