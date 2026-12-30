package com.otusfoss.mail.core.dates.domain

import kotlin.test.Test

/** Every way of writing a date, so that each can stand beside each. */
private val WRITTEN =
    listOf(
        "2027-01-29",
        "29.01.2027",
        "29.01.",
        "29/01/2027",
        "29-01-2027",
        "29 January 2027",
        "29. Januar",
        "January 29",
        "Jan 29, 2027",
        "1 Mar",
        "mar 8 mar",
        "5. Mar.",
        "Mon 1 Mar",
        "lun. 29/01/2027",
        "Di 2. März",
        "Friday, 29 January",
    )
private val SEPARATORS = listOf("", " ", ",", ", ", " - ", "-", "/", ".", " | ")

/** Dates side by side, as card statements and course lists print them, must never throw. */
class SideBySideDatesTest {
    @Test
    fun twoAndThreeDates() {
        SEPARATORS.forEach { separator ->
            WRITTEN.forEach { first ->
                WRITTEN.forEach { second ->
                    readAll("$first$separator$second")
                    WRITTEN.forEach { third -> readAll("$first$separator$second$separator$third") }
                }
            }
        }
    }

    @Test
    fun theLinesThatThrew() =
        check(
            DateCase("a statement", "1 Mar 2 Mar Grocer £12.00\nFee due on 5 February 2027.", "Due 2027-02-05"),
            DateCase("a course", "Corso: 1 mar, 8 mar\nFee due on 5 February 2027.", "Due 2027-02-05"),
            DateCase("a Kurs", "Kurs: 5. Mar. 12.03.2027\nFee due on 5 February 2027.", "Due 2027-02-05"),
        )

    private fun readAll(text: String) {
        val line = DateLine(text)
        line.dates.indices.forEach { line.crowded(it) }
    }
}
