package com.otusfoss.mail.core.dates.domain

import com.otusfoss.mail.core.codes.domain.CodeMail
import com.otusfoss.mail.core.codes.domain.findSignInCode
import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.seconds
import kotlin.time.measureTime

/** A megabyte, far past what the finder reads of one text. */
private const val SIZE = 1_000_000

/** Generous, for a shared machine; a slip to quadratic work takes far longer. */
private val SOON = 10.seconds

private fun repeated(
    piece: String,
    length: Int = SIZE,
): String = piece.repeat(length / piece.length)

/** Reads [text] as a subject and as a body, and as sign-in mail for its code's lifetime. */
private fun readsSoon(vararg texts: String) =
    texts.forEach { text ->
        val took =
            measureTime {
                findWrittenDates(DateMail(text, listOf(text, "Due 29.01.2027\n$text"), LocalDate.parse(ARRIVED)))
                findSignInCode(CodeMail("Your code is 482913", listOf(text)))
            }
        assertTrue(took < SOON, "${text.take(40)}… took $took")
    }

class HostileDatesTest {
    @Test
    fun digitsAndDots() =
        readsSoon(
            repeated("1."),
            repeated("29.01."),
            repeated("1"),
            repeated("12/12/"),
            repeated("2027-01-"),
        )

    @Test
    fun aHundredThousandDates() =
        readsSoon(
            "29.01.2027 ".repeat(100_000),
            "29.01.2027\n".repeat(100_000),
            "29 Jan ".repeat(100_000),
        )

    @Test
    fun oneLineWithoutSpaces() =
        readsSoon(
            repeated("a"),
            repeated("due"),
            repeated("Testphase"),
            repeated("www."),
        )

    @Test
    fun aPhraseOverAndOver() =
        readsSoon(
            repeated("due "),
            "29.01.2027 " + repeated("is due "),
            "29.01.2027. " + repeated("fällig "),
            repeated("your reservation for on "),
            repeated("verlängert sich am ") + "29.01.2027",
            repeated("by ") + "29.01.2027",
            repeated("ab. ") + "due 29.01.2027",
            repeated("Due\n29.01.2027\nx\n"),
            repeated("valid for "),
            repeated("within 1 minute ", length = 20_000),
            repeated("it expires in 10 minutes ", length = 20_000),
        )

    @Test
    fun mixedScripts() {
        readsSoon(repeated("Fällig 期限 استحقاق срок ٢٩.٠١.٢٠٢٧ 👩‍👩‍👧 İ ß "), repeated("\u200B\u202E\uFEFF\u0000 "))
        check(
            DateCase("Arabic digits", "Due ٢٩.٠١.٢٠٢٧", "Due 2027-01-29"),
            DateCase("full width digits", "Due ２９.０１.２０２７", "Due 2027-01-29"),
            DateCase("invisible characters", "Du\u200Be 29.\u00AD01.2027", "Due 2027-01-29"),
            DateCase("no-break spaces and dashes", "Due\u00A0\u2013 29.01.2027", "Due 2027-01-29"),
            DateCase("a letter that lowercases to two", "İİİ Due 29.01.2027", "Due 2027-01-29"),
        )
    }

    @Test
    fun aTextCutInTheMiddleOfADateDropsThatLine() {
        val filler = "x".repeat(63_979) + "\n"
        val cut = filler + "Please pay by 29.01.2027"
        assertEquals("", read(findWrittenDates(DateMail("", listOf(cut), LocalDate.parse(ARRIVED)))))
    }

    @Test
    fun manyTextsAreReadOnlySoFar() {
        val texts = List(1_000) { "Due 29.01.2027" }
        val mail = DateMail("", texts, LocalDate.parse(ARRIVED))
        assertTrue(measureTime { findWrittenDates(mail) } < SOON)
    }
}
