package com.otusfoss.mail.core.dates.domain

import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class WithdrawalTest {
    private val outbound = leg(12)
    private val inbound = leg(15)

    private fun takesBack(
        withdrawal: Withdrawal,
        date: MailDate,
    ) = NewerMails()
        .apply {
            add(MailStatement(withdrawals = listOf(withdrawal)))
        }.covers(date, sender = null) { emptySet() }

    @Test
    fun withoutADayItTakesBackEveryDateOfItsKind() {
        val visitOff = Withdrawal(DateKind.Event)

        assertTrue(takesBack(visitOff, outbound))
        assertTrue(takesBack(visitOff, inbound))
        assertFalse(takesBack(Withdrawal(DateKind.Due), outbound))
    }

    @Test
    fun withADayItTakesBackOnlyThatDay() {
        val outboundOff = Withdrawal(DateKind.Event, LocalDate(2027, 3, 12))

        assertTrue(takesBack(outboundOff, outbound))
        assertFalse(takesBack(outboundOff, inbound))
    }

    @Test
    fun aDateTheUserMovedIsStillTheOneItsMailStated() {
        val moved = outbound.movedTo(LocalDate(2027, 3, 20), outbound.time, TimeZone.UTC)

        assertTrue(takesBack(Withdrawal(DateKind.Event, LocalDate(2027, 3, 12)), moved))
        assertFalse(takesBack(Withdrawal(DateKind.Event, LocalDate(2027, 3, 20)), moved))
    }
}
