package com.otusfoss.mail.core.dates.domain

import kotlin.test.Test

/** A table read cell by cell must not hand a label the date of another one. */
class ColumnDatesTest {
    @Test
    fun allLabelsFirst() =
        check(
            DateCase("two columns", "Date\nAmount\nDue date\n20.01.2027\nCHF 84.60\n19.02.2027"),
            DateCase("a date label above", "Invoice date\nDue date\n20.01.2027\n19.02.2027"),
            DateCase("a date label above, one value", "Datum\nZahlbar bis\n20.01.2027"),
        )

    @Test
    fun labelThenValue() =
        check(
            DateCase(
                "in turn",
                "Invoice date\n20.01.2027\nDue date\n19.02.2027\nAmount\nCHF 84.60",
                "Due 2027-02-19",
            ),
            DateCase(
                "a name above",
                "Customer\nJane Example\nDue date\n19.02.2027\nAmount\nCHF 84.60",
                "Due 2027-02-19",
            ),
        )
}
