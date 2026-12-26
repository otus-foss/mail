package com.otusfoss.mail.core.dates.domain

import com.otusfoss.mail.core.text.folded
import kotlin.test.Test
import kotlin.test.assertEquals

/** A line and each date read on it, as "2027-01-29" or "?-01-29", two readings joined by "|". */
private class Written(
    val rule: String,
    val line: String,
    vararg val dates: String,
)

private fun written(vararg cases: Written) {
    val wrong =
        cases.mapNotNull { case ->
            val found = writtenDates(case.line, case.line.folded()).map(::shown)
            "${case.rule}: expected ${case.dates.toList()}, read $found".takeIf { found != case.dates.toList() }
        }
    assertEquals("", wrong.joinToString("\n"))
}

private fun shown(date: WrittenDate): String =
    date.readings.joinToString("|") { reading ->
        val month = "${reading.month}".padStart(2, '0')
        val day = "${reading.day}".padStart(2, '0')
        "${reading.year ?: "?"}-$month-$day"
    }

private const val DATE = "2027-01-29"
private const val OPEN = "?-01-29"

class WrittenDatesTest {
    @Test
    fun numbers() =
        written(
            Written("ISO", "2027-01-29", DATE),
            Written("ISO with slashes", "2027/01/29", DATE),
            Written("dotted", "29.01.2027", DATE),
            Written("one digit", "29.1.2027", DATE),
            Written("spaced", "29. 1. 2027", DATE),
            Written("two digit year", "29.01.27", DATE),
            Written("no year", "29.01.", OPEN),
            Written("no year, short", "29.1.", OPEN),
            Written("dotted is day first", "02.03.2027", "2027-03-02"),
            Written("slashed, day first", "29/01/2027", DATE),
            Written("slashed, month first", "01/29/2027", DATE),
            Written("dashed", "29-01-2027", DATE),
            Written("either way round", "02/03/2027", "2027-03-02|2027-02-03"),
            Written("equal numbers", "02/02/2027", "2027-02-02"),
            Written("two dates", "29.01. - 31.01.", OPEN, "?-01-31"),
            Written("a time after a yearless date", "29.01. 14 Uhr", OPEN),
        )

    @Test
    fun names() =
        written(
            Written("German", "29. Januar 2027", DATE),
            Written("German, short", "29. Jan. 2027", DATE),
            Written("day month", "29 Jan 2027", DATE),
            Written("hyphens", "29-Jan-2027", DATE),
            Written("month day", "January 29, 2027", DATE),
            Written("ordinal", "January 29th 2027", DATE),
            Written("of", "the 29th of January 2027", DATE),
            Written("French first", "1er février 2027", "2027-02-01"),
            Written("Italian first", "1° febbraio 2027", "2027-02-01"),
            Written("no year", "29 janvier", OPEN),
            Written("no year, month day", "Jan 29", OPEN),
            Written("no accents", "1 fevrier", "?-02-01"),
            Written("Austrian and Swiss", "29 Jänner", OPEN),
            Written("a time after the name", "29 January 14:00", OPEN),
            Written("a weekday that is also a month", "mar 29 gennaio 2027", DATE),
        )

    @Test
    fun weekdaysBelongToTheDate() {
        val line = "bis Freitag, den 29. Januar"
        val date = writtenDates(line, line.folded()).single()
        assertEquals("Freitag, den 29. Januar", line.substring(date.range))
    }

    @Test
    fun partsOfSomethingLongerAreNoDates() =
        written(
            Written("a version", "1.2.2027.4"),
            Written("a path", "12/01/2027/8"),
            Written("an address", "192.168.1.1."),
            Written("a phone number", "+41.44.29.01.2027"),
            Written("a file", "invoice_2027-01-29.pdf"),
            Written("a number", "INV-2027-01-29"),
            Written("a name after it", "2027-01-29.pdf"),
            Written("a range of one piece", "29.01.2027-31.01.2027"),
            Written("letters around", "v29.01.2027"),
            Written("a section", "§ 3.1."),
            Written("a short year with slashes", "29/01/27"),
            Written("no such day", "31.02.2027"),
            Written("no such month", "29.13.2027"),
            Written("a short year after a name", "29 January 27"),
            Written("an amount", "CHF 12.05."),
            Written("an amount before the sign", "12.05. EUR"),
        )
}

/** A long number that stands where the year does, and is none, leaves no day to trust. */
class UnreadableYearDatesTest {
    @Test
    fun aDateBeforeAYearThatIsNoneIsNotRead() =
        check(
            DateCase("English", "Please pay this invoice by 3 March 9999."),
            DateCase("month first", "Please pay this invoice by March 3, 9999."),
            DateCase("German", "Rechnung: zahlbar bis 3. März 9999."),
            DateCase("French", "Facture à régler avant le 3 mars 9999."),
            DateCase("Italian", "Fattura da pagare entro il 3 marzo 9999."),
            DateCase("five digits", "Please pay this invoice by 3 March 20270."),
            DateCase("a year", "Please pay this invoice by 3 March 2027.", "Due 2027-03-03"),
            DateCase("an hour of the day", "Please pay this invoice by 3 March 1400 hrs.", "Due 2027-03-03"),
        )

    @Test
    fun aShortYearFarFromTheMailIsNotTakenForTheNearOne() =
        check(DateCase("an apostrophe", "Appointment: 29 January, '28 at 14:00", arrived = "2026-12-20"))

    @Test
    fun aDayAndMonthThatCouldSwapFarAheadStayUnread() =
        check(DateCase("ten or twelve", "Due date: 10/12/2031", subject = "Your invoice", arrived = "2026-11-01"))
}
