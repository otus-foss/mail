package com.otusfoss.mail.core.dates.domain

import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals

/** How times, months, direction characters and broken lines are read. */
class ReadingDatesTest {
    @Test
    fun times() =
        check(
            DateCase(
                "minutes after Uhr",
                "Ihr Termin am 29.01.2027 um 14 Uhr 30 ist fest.",
                "Event 2027-01-29 14:30",
            ),
            DateCase("a named zone", "Your appointment is on 29 January at 3:00 pm ET.", "Event 2027-01-29"),
            DateCase("a German zone", "Ihr Termin am 29.01.2027 um 14:00 MEZ.", "Event 2027-01-29"),
            DateCase("Greenwich", "Your appointment is on 29 January, 14:00 GMT.", "Event 2027-01-29"),
        )

    @Test
    fun monthsAndDirections() =
        check(
            DateCase("Austrian January", "Zahlbar bis 29. Jänner 2027", "Due 2027-01-29"),
            DateCase("its short form", "Zahlbar bis 29. Jän. 2027", "Due 2027-01-29"),
            DateCase("a direction mark", "Due date: \u200E11.02.2027", "Due 2027-02-11"),
            DateCase("an override", "Due date: \u202E11.02.2027\u202C", "Due 2027-02-11"),
        )

    @Test
    fun aQuoteHoldsNoDirectionCharacter() {
        val mail = DateMail("", listOf("Zahlbar\u202E bis 11.02.2027"), LocalDate.parse(ARRIVED))
        val words = findWrittenDates(mail).single().source as DateSource.Words
        assertEquals("Zahlbar bis 11.02.2027", words.text)
    }

    @Test
    fun renewalsThatPassedLately() =
        check(
            DateCase("passed two weeks ago", "Your subscription. Next payment date 5 January"),
            DateCase(
                "long past, so next year's",
                "Your subscription. Next payment date 5 December",
                "Renewal 2027-12-05",
            ),
        )

    @Test
    fun aListSubjectInThePlural() =
        check(
            DateCase(
                "bills",
                "Payment due 29 January.",
                "Due 2027-01-29",
                subject = "Your bills for January",
                fromList = true,
            ),
        )

    @Test
    fun brokenLines() =
        check(
            DateCase(
                "a sentence broken before its date",
                "Bitte überweisen Sie den offenen Betrag von CHF 84 bis zum\n1. Februar 2027 auf unser Konto.",
                "Due 2027-02-01",
            ),
            DateCase(
                "a long line, found past its first piece",
                "word ".repeat(1_000) + "Please pay by 29 January.",
                "Due 2027-01-29",
            ),
        )
}
