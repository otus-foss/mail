package com.otusfoss.mail.core.dates.domain

import kotlin.test.Test

private const val DUE = "Due 2027-05-12"
private const val VISIT = "Event 2027-05-12 10:00"

/** "May" is a month in "your May invoice" and a verb in "your invoice may be due". */
class MayDatesTest {
    @Test
    fun aBillForMayIsDue() =
        check(
            mail("invoice", "Your May invoice is due by 12 May 2027.", DUE),
            mail("for May", "Your invoice for May is due on 12 May 2027.", DUE),
            mail("payment", "The payment for May is due by 12 May 2027.", DUE),
            mail("rent", "Please pay the rent for May by 12 May 2027.", DUE),
            mail("the bill", "The May bill of £38.00 is due on May 12, 2027.", DUE),
        )

    @Test
    fun aVisitInMayIsRead() =
        check(
            mail("your May", "Your May appointment is on Wednesday 12 May 2027 at 10 am.", VISIT),
            mail("in May", "Your appointment in May is confirmed: Wednesday 12 May 2027 at 10 am.", VISIT),
            mail("April", "Your April appointment is on Wednesday 12 May 2027 at 10 am.", VISIT),
        )

    @Test
    fun whatMayBeGivesNoDate() =
        check(
            mail("may be due", "Your invoice may be due by 12 May 2027."),
            mail("a sum may be due", "Your invoice of £21 may be due by 12 May 2027."),
            mail("may pay", "You may pay by 12 May 2027."),
            mail("may be", "Your visit may be on Wednesday 12 May 2027 at 10 am."),
            mail("may see", "We may see you on Wednesday 12 May 2027 at 10 am."),
        )
}
