package com.otusfoss.mail.core.dates.domain

import kotlin.test.Test

private const val DUE = "Due 2027-01-29"
private const val VISIT = "Your appointment is on 29 January"
private const val DAY = "Event 2027-01-29"

/** Ways a time and a due label are written. */
class SmallFormsDatesTest {
    @Test
    fun aZoneInWordsDropsTheTime() =
        check(
            DateCase("Eastern", "$VISIT at 10:00 AM Eastern Time.", DAY),
            DateCase("UK", "$VISIT at 15:00 (UK time).", DAY),
            DateCase("Pacific", "$VISIT at 9 pm Pacific.", DAY),
            DateCase("local", "Ihr Termin am 29.01.2027 um 15:00 Ortszeit.", "$DAY 15:00"),
        )

    @Test
    fun moreWaysToWriteATime() =
        check(
            DateCase("brackets", "Termin 29.01.2027 (10:20 Uhr)", "$DAY 10:20"),
            DateCase("a pipe", "Termin 29.01.2027 | 10:20 Uhr", "$DAY 10:20"),
            DateCase("dots", "Termin: 29.01.2027, 10.30-11.15 Uhr", "$DAY 10:30 45m"),
            DateCase("ore", "Appuntamento: 29 gennaio 2027, ore 9", "$DAY 09:00"),
            DateCase("h", "Rendez-vous : 29 janvier 2027, h 15.45", "$DAY 15:45"),
        )

    @Test
    fun moreDueLabels() =
        check(
            DateCase("no space", "Due 29 January 2027.Please pay", DUE),
            DateCase("a star", "Due date*: 29 January 2027", DUE),
            DateCase("a pipe", "Due date | 29 January 2027", DUE),
            DateCase("UTC", "Due date (UTC): 29 January 2027", DUE),
            DateCase("a stamp", "Due date: 2027-01-29T00:00:00Z", DUE),
            DateCase("a file name", "Due date: see 29.01.2027.pdf"),
        )
}
