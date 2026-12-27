package com.otusfoss.mail.core.dates.domain

import com.otusfoss.mail.core.codes.domain.CodeMail
import com.otusfoss.mail.core.codes.domain.findSignInCode
import com.otusfoss.mail.testing.withinTime
import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Duration.Companion.seconds

/** A megabyte, far past what the finder reads of one text. */
private const val SIZE = 1_000_000

/** What the finder reads of one text. */
private const val ONE_LINE = 64_000

/** Generous, for a shared machine; a slip to quadratic work takes far longer. */
private val SOON = 10.seconds

private fun repeated(
    piece: String,
    length: Int = SIZE,
): String = piece.repeat(length / piece.length)

/** Reads [text] as a subject and as a body, and as sign-in mail for its code's lifetime. */
private fun readsSoon(vararg texts: String) =
    texts.forEach { text ->
        withinTime(SOON, "${text.take(40)}…") {
            val mail = DateMail(text, listOf(text, "Due 29.01.2027\n$text"), LocalDate.parse(ARRIVED))
            findWrittenDates(mail)
            withdrawals(mail)
            findSignInCode(CodeMail("Your code is 482913", listOf(text)))
        }
    }

class HostileDatesTest {
    @Test
    fun aRowOfThreeDigitNumbers() = readsSoon(repeated("123 ", ONE_LINE))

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
    fun aLongMailThatTellsOfPaymentsAndCancellations() =
        readsSoon(
            repeated("Invoice 88213 was paid.\n"),
            repeated("Amount due: £84.17\nYour payment of £84.17 was received.\n"),
            repeated("No payment is needed. Status: Cancelled.\n"),
            repeated("We have cancelled your Friday's session is off "),
        )

    @Test
    fun mixedScripts() {
        readsSoon(repeated("Fällig 期限 استحقاق срок ٢٩.٠١.٢٠٢٧ 👩‍👩‍👧 İ ß "), repeated("\u200B\u202E\uFEFF\u0000 "))
        check(
            DateCase("Arabic digits", "Due ٢٩.٠١.٢٠٢٧", "Due 2027-01-29"),
            DateCase("full width digits", "Due ２９.０１.２０２７", "Due 2027-01-29"),
            DateCase("invisible characters", "Du\u200Be 29.\u00AD01.2027", "Due 2027-01-29"),
            DateCase("no-break spaces and dashes", "Due\u00A0\u2013 29.01.2027", "Due 2027-01-29"),
            DateCase("a letter that lowercases to two", "İİİ Due: 29.01.2027", "Due 2027-01-29"),
        )
    }

    @Test
    fun aTextCutInTheMiddleOfADateDropsThatLine() {
        val filler = "x".repeat(63_979) + "\n"
        val cut = filler + "Please pay by 29.01.2027"
        assertEquals("", read(findWrittenDates(DateMail("", listOf(cut), LocalDate.parse(ARRIVED)))))
    }

    /** One line as long as the finder reads, for each rule that looks around a phrase or a date. */
    @Test
    fun oneLongLineForEachPattern() {
        val phrases =
            listOf("pay by ", "bitte geben Sie bis ", "bitte reichen ", "bis spätestens ", "we will reply by ") +
                listOf("you can return by ", "not nothing by pay ", "if cancel before pay ", "due within ") +
                listOf("in 30 days due ", "zahlbar innert ", "invoice (29.01.2027) due ", "vom 29.01.2027 fällig ") +
                listOf("until 29.01.2027 your plan renews ", "29.01.2027, and or fällig ", "your appointment ") +
                listOf("is scheduled for ", "was confirmed on 29.01.2027 ", "cancel your booking for ") +
                listOf("your free trial of ", "verlängert sich ", "this invoice has been ", "ihre rechnung wurde ") +
                listOf("payment received ", "wurde abgesagt muss ", "our office has ", "24 Stunden storniert ") +
                listOf("due by 11:59 pm ", "due for \$ 9.99 ", "date limite de remise ", "am 29.01.2027 um 14 Uhr ")
        readsSoon(*phrases.map { repeated(it, length = ONE_LINE) }.toTypedArray())
    }

    @Test
    fun oneLongLineForEachAllowedForm() {
        val phrases =
            listOf("we confirm your ", "your appointment with Dr ", "at the for 4 29.01.2027 your booking ") +
                listOf("sie haben am 29.01.2027 einen ", "on 29.01.2027 you have an appointment ", "dear sam, ") +
                listOf("please pay by ", "wir bitten, bis ", "you must by ", "payment is required by ") +
                listOf(", pay by ", "invoice must be paid by ", "muss bis bezahlt ", "deadline ", "return by ") +
                listOf("scadenza ", "amount due: 0 ", "zahlung erhalten ", "vacancy cv ", "appointment 29.01.2027 ") +
                listOf("next payment ", "plan will be charged ", "(10:20 uhr) ", "29.01.2027.Due date (utc) ")
        readsSoon(*phrases.map { repeated(it, length = ONE_LINE) }.toTypedArray())
    }

    @Test
    fun oneLongLineForEachNewerForm() {
        val phrases =
            listOf("your appointment on 29.01.2027 and ", "your booking on 29.01.2027, at the ", "if you cancel ") +
                listOf("your appointment has been moved to ", "ihr termin wurde auf den ", "when: 29.01.2027 ") +
                listOf("departure: arrival: ", "your vehicle booked in for ", "you have until 29.01.2027 to ") +
                listOf("free trial of ", "your subscription will continue ", "can you pay by 29.01.2027? yes ") +
                listOf("please note that ", "the report must be filed by ", "engineer will ", "Booking\n29.01.2027 ") +
                listOf("call at your property on 29.01.2027 ", "see you on 29.01.2027 at 10:00 ", "let us know if ") +
                listOf("booking confirmed ", "we will charge on ", "gebt bis 29.01.2027, ")
        readsSoon(*phrases.map { repeated(it, length = ONE_LINE) }.toTypedArray())
        readsSoon(repeated("Outward\n29.01.2027, 10:00\n"), repeated("Show Name\nSat 30.01.2027, 20:00\n"))
    }

    @Test
    fun oneLongLineForEachWayToTakeADateBack() {
        val phrases =
            listOf("sorry the 28th is ", "am Donnerstag bin ich ", "jeudi je ne ", "giovedì non ", "we are closed ") +
                listOf("your payment has ", "ihre zahlung ist ", "we can see you on Thursday ", "instead ") +
                listOf("your place has been given ", "der Termin wurde an jemand ", "we'll be in touch ") +
                listOf("another date sick refund ", "works for me 29.01.2027 at 10 ", "muss am ", "so it's now ") +
                listOf("kann ich am Donnerstag ", "your insurer has ", "account is ", "wird morgen aus uns ")
        readsSoon(*phrases.map { repeated(it, length = ONE_LINE) }.toTypedArray())
    }

    @Test
    fun manyRowsOfATable() =
        readsSoon(
            "Date 29.01.2027\nTime 10:20\n".repeat(2_000),
            "1 Mar 2 Mar Grocer £12.00\n".repeat(40),
            "Total bitte überweisen Sie den Betrag bis zum\n29.01.2027 84.60\n".repeat(1_000),
        )

    @Test
    fun oneLongLineForEachLifetimeRule() {
        val phrases =
            listOf("valid for 1 hour and ", "1 minute 1 hour ", "within not new 5 minutes ", "enter the code within ") +
                listOf("login code password reset ", "temporary password session trial ", "10 Minuten gültig ")
        readsSoon(*phrases.map { repeated(it, length = ONE_LINE) }.toTypedArray())
    }

    @Test
    fun aTableOfManyLabels() = readsSoon("Due date\n29.01.2027\n".repeat(5_000), "Name\n".repeat(20_000))

    @Test
    fun bodiesShareOneBudget() {
        val filler = repeated("word ", length = ONE_LINE)
        val due = "Due 29.01.2027"
        val within = DateMail("", listOf(filler, due), LocalDate.parse(ARRIVED))
        val past = DateMail("", listOf(filler, filler, due), LocalDate.parse(ARRIVED))
        assertEquals("Due 2027-01-29", read(findWrittenDates(within)))
        assertEquals("", read(findWrittenDates(past)))
    }

    @Test
    fun manyTextsAreReadOnlySoFar() {
        val texts = List(1_000) { "Due 29.01.2027" }
        val mail = DateMail("", texts, LocalDate.parse(ARRIVED))
        withinTime(SOON) { findWrittenDates(mail) }
    }

    @Test
    fun numbersThatAreNoTimesAreLeftAlone() {
        val body = (1..4_000).joinToString("\n") { "See you #${it.toString().padStart(4, '0')}." }
        check(mail("Notes", body))
    }
}
