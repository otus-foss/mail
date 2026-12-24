package com.otusfoss.mail.core.dates.domain

import kotlin.test.Test

/** A line that stands many times is read once, and still counts wherever it stands. */
class RepeatedLinesDatesTest {
    @Test
    fun aStateOfPaymentCountsAtItsLastPlace() =
        check(
            DateCase("before the sum only", "$STATE\n$SUM\n$DUE", "Due 2027-01-29"),
            DateCase("before and after it", "$STATE\n$SUM\n$DUE\n$STATE"),
        )

    @Test
    fun aMailOfEqualLinesKeepsItsOneDate() =
        check(
            DateCase("plain lines", "$PROSE\n".repeat(500) + "$SUM\n$DUE\n" + "$PROSE\n".repeat(500), "Due 2027-01-29"),
        )

    private companion object {
        const val STATE = "Payment status: Completed"
        const val SUM = "Amount due: £80.00"
        const val DUE = "Due date: 29 January 2027"
        const val PROSE = "Here is some plain prose about nothing in particular."
    }
}
